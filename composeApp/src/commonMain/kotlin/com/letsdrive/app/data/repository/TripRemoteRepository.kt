package com.letsdrive.app.data.repository

import com.letsdrive.app.data.model.MeetingPointDto
import com.letsdrive.app.data.model.ParticipantDto
import com.letsdrive.app.data.model.ParticipantLocationDto
import com.letsdrive.app.data.model.SeparationCheckResultDto
import com.letsdrive.app.data.model.TripDto
import com.letsdrive.app.data.model.UserProfileDto
import com.letsdrive.app.data.remote.AppLogger
import com.letsdrive.app.data.remote.SupabaseConfig
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.query.filter.FilterOperator
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class TripRemoteRepository {

    companion object {
        private const val INVITE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val INVITE_LENGTH = 8
        private var realtimeChannelSeq = 0L

        /**
         * Gera código de convite de 8 caracteres sem letras/dígitos ambíguos (>10^12 combinações).
         */
        fun generateInviteCode(): String {
            val body = buildString(INVITE_LENGTH) {
                repeat(INVITE_LENGTH) {
                    append(INVITE_ALPHABET.random())
                }
            }
            return "#$body"
        }
    }

    private val postgrest get() = SupabaseConfig.postgrest

    private inline fun <T> runLogged(operation: String, block: () -> T): Result<T> {
        return try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.warn("TripRemoteRepo", "$operation falhou", t)
            Result.failure(t)
        }
    }

    /**
     * Cria uma nova viagem no banco PostgreSQL PostGIS.
     */
    suspend fun createTrip(trip: TripDto): Result<TripDto> {
        return runLogged("createTrip") {
            postgrest.from("trips")
                .insert(trip) {
                    select()
                }
                .decodeSingle<TripDto>()
        }
    }

    /**
     * Tenta criar a sala com novos códigos de convite em caso de colisão (`invite_code` único).
     */
    suspend fun createTripWithRetry(baseTrip: TripDto, maxAttempts: Int = 3): Result<TripDto> {
        var lastError: Throwable? = null
        repeat(maxAttempts.coerceAtLeast(1)) { attempt ->
            val candidateCode = if (attempt == 0 && baseTrip.inviteCode.isNotBlank()) {
                baseTrip.inviteCode
            } else {
                generateInviteCode()
            }
            val result = createTrip(baseTrip.copy(inviteCode = candidateCode))
            if (result.isSuccess) return result

            val err = result.exceptionOrNull()
            lastError = err
            val msg = err?.message.orEmpty().lowercase()
            val isCodeCollision = msg.contains("duplicate") || msg.contains("unique") || msg.contains("23505")
            if (!isCodeCollision) {
                return Result.failure(err ?: IllegalStateException("Não foi possível criar a sala."))
            }
        }
        return Result.failure(lastError ?: IllegalStateException("Não foi possível gerar código único para a sala."))
    }

    /**
     * Valida se a sala existe e está ativa (`ACTIVE`) e ingressa via RPC segura `join_trip_by_code`
     * (com fallback compatível caso a função RPC ainda não esteja publicada).
     */
    suspend fun joinTripByCode(
        inviteCode: String,
        userId: String,
        displayName: String,
        vehicleLabel: String,
        role: String
    ): Result<Pair<TripDto, ParticipantDto>> {
        val normalized = inviteCode.trim().uppercase().let {
            if (it.startsWith("#")) it else "#$it"
        }
        if (normalized.removePrefix("#").isBlank()) {
            return Result.failure(IllegalArgumentException("Informe o código da sala para entrar."))
        }

        val rpcParams = buildJsonObject {
            put("p_code", normalized)
            put("p_name", displayName.trim().ifBlank { "Participante" })
            put("p_label", vehicleLabel.trim().ifBlank { "Veículo" })
            put("p_role", role)
        }

        val rpcResult = runCatching {
            val response = postgrest.rpc("join_trip_by_code", rpcParams)
            val participant = runCatching { response.decodeAs<ParticipantDto>() }
                .recoverCatching { response.decodeSingle<ParticipantDto>() }
                .getOrThrow()
            val trip = getTripById(participant.tripId).getOrNull()
                ?: error("Não foi possível carregar os dados da sala $normalized.")
            trip to participant
        }

        if (rpcResult.isSuccess) return rpcResult

        val rpcError = rpcResult.exceptionOrNull()
        val msg = rpcError?.message.orEmpty()
        val isTripNotFound = msg.contains("TRIP_NOT_FOUND", ignoreCase = true)
        val isAuthRequired = msg.contains("AUTH_REQUIRED", ignoreCase = true)
        if (isTripNotFound) {
            return Result.failure(IllegalArgumentException("Sala $normalized não encontrada ou viagem já encerrada."))
        }
        if (isAuthRequired) {
            return Result.failure(IllegalStateException("Sessão necessária no Supabase para entrar na sala."))
        }

        val missingRpc = msg.contains("PGRST202", ignoreCase = true) ||
            msg.contains("Could not find the function", ignoreCase = true)
        if (!missingRpc) {
            return Result.failure(rpcError ?: IllegalStateException("Erro ao entrar na sala $normalized."))
        }

        // Fallback compatível com schema anterior à criação da RPC join_trip_by_code
        return runCatching {
            val foundTrip = getTripByInviteCode(normalized).getOrThrow()
                ?: error("Sala $normalized não encontrada.")
            val tripId = foundTrip.id
                ?: error("Dados inválidos para a sala $normalized.")
            if (foundTrip.status != "ACTIVE") {
                error("A viagem $normalized já foi encerrada.")
            }
            val joined = joinTrip(
                ParticipantDto(
                    tripId = tripId,
                    userId = userId,
                    displayName = displayName.trim().ifBlank { "Participante" },
                    vehicleOrStatusLabel = vehicleLabel.trim().ifBlank { "Veículo" },
                    role = role
                )
            ).getOrThrow()
            foundTrip to joined
        }
    }

    /**
     * Busca uma viagem ativa através do código de convite (Ex: #AB12CD34).
     */
    suspend fun getTripByInviteCode(inviteCode: String): Result<TripDto?> {
        return runLogged("getTripByInviteCode") {
            val normalized = inviteCode.trim().uppercase().let {
                if (it.startsWith("#")) it else "#$it"
            }
            postgrest.from("trips")
                .select {
                    filter {
                        eq("invite_code", normalized)
                    }
                }
                .decodeSingleOrNull<TripDto>()
        }
    }

    /**
     * Busca uma viagem pelo ID para sincronizar limite de separação e status.
     */
    suspend fun getTripById(tripId: String): Result<TripDto?> {
        return runLogged("getTripById") {
            postgrest.from("trips")
                .select {
                    filter {
                        eq("id", tripId)
                    }
                }
                .decodeSingleOrNull<TripDto>()
        }
    }

    /**
     * Registra ou atualiza o participante na viagem sem duplicar o par (trip_id, user_id).
     */
    suspend fun joinTrip(participant: ParticipantDto): Result<ParticipantDto> {
        return runLogged("joinTrip") {
            postgrest.from("participants")
                .upsert(participant) {
                    onConflict = "trip_id,user_id"
                    select()
                }
                .decodeSingle<ParticipantDto>()
        }
    }

    /**
     * Remove o participante da viagem ao sair ou encerrar a sala.
     */
    suspend fun leaveTrip(participantId: String): Result<Unit> {
        return runLogged("leaveTrip") {
            postgrest.from("participants")
                .delete {
                    filter {
                        eq("id", participantId)
                    }
                }
        }
    }

    /**
     * Marca o participante como tendo saído da sala sem remover seu vínculo de histórico,
     * limpando também sua localização em tempo real.
     */
    suspend fun softLeaveTrip(participantId: String, softLeftVehicleLabel: String): Result<Unit> {
        deleteParticipantLocation(participantId)
        return runLogged("softLeaveTrip") {
            postgrest.from("participants")
                .update(
                    {
                        set("vehicle_or_status_label", softLeftVehicleLabel)
                    }
                ) {
                    filter {
                        eq("id", participantId)
                    }
                }
        }
    }

    /**
     * Remove uma viagem encerrada do histórico remoto do usuário:
     * apaga o vínculo de participante e, quando criador, apaga a viagem em cascata.
     */
    suspend fun deleteFinishedTripFromRemoteHistory(tripId: String, userId: String): Result<Unit> {
        return runLogged("deleteFinishedTripFromRemoteHistory") {
            postgrest.from("participants")
                .delete {
                    filter {
                        eq("trip_id", tripId)
                        eq("user_id", userId)
                    }
                }
            runCatching {
                postgrest.from("trips")
                    .delete {
                        filter {
                            eq("id", tripId)
                            eq("creator_id", userId)
                        }
                    }
            }
            Unit
        }
    }

    /**
     * Lista todos os participantes vinculados à viagem.
     */
    suspend fun getTripParticipants(tripId: String): Result<List<ParticipantDto>> {
        return runLogged("getTripParticipants") {
            postgrest.from("participants")
                .select {
                    filter {
                        eq("trip_id", tripId)
                    }
                }
                .decodeList<ParticipantDto>()
        }
    }

    /**
     * Lista todas as localizações geoespaciais atuais dos participantes da viagem.
     */
    suspend fun getTripLocations(tripId: String): Result<List<ParticipantLocationDto>> {
        return runLogged("getTripLocations") {
            postgrest.from("participant_locations")
                .select {
                    filter {
                        eq("trip_id", tripId)
                    }
                }
                .decodeList<ParticipantLocationDto>()
        }
    }

    /**
     * Atualiza a localização geoespacial do participante (PostGIS Point 4326).
     */
    suspend fun updateLocation(location: ParticipantLocationDto): Result<Unit> {
        return runLogged("updateLocation") {
            postgrest.from("participant_locations")
                .upsert(location)
        }
    }

    /**
     * Remove a localização em tempo real do participante (ex: ao pausar compartilhamento ou sair).
     */
    suspend fun deleteParticipantLocation(participantId: String): Result<Unit> {
        return runLogged("deleteParticipantLocation") {
            postgrest.from("participant_locations")
                .delete {
                    filter {
                        eq("participant_id", participantId)
                    }
                }
        }
    }

    /**
     * Remove todas as localizações em tempo real da viagem ao encerrar (retenção mínima de dados).
     */
    suspend fun deleteTripLocations(tripId: String): Result<Unit> {
        return runLogged("deleteTripLocations") {
            postgrest.from("participant_locations")
                .delete {
                    filter {
                        eq("trip_id", tripId)
                    }
                }
        }
    }

    /**
     * Atualiza `participants.is_sharing_location` no Supabase e, ao desativar, remove a última posição.
     */
    suspend fun setParticipantSharingLocation(participantId: String, isSharing: Boolean): Result<Unit> {
        val updateResult = runLogged("setParticipantSharingLocation") {
            postgrest.from("participants")
                .update(
                    {
                        set("is_sharing_location", isSharing)
                    }
                ) {
                    filter {
                        eq("id", participantId)
                    }
                }
            Unit
        }
        if (!isSharing) {
            deleteParticipantLocation(participantId)
        }
        return updateResult
    }

    /**
     * Persiste um ponto de reencontro confirmado pelo grupo e atualiza `trips.selected_meeting_point_id`.
     */
    suspend fun confirmMeetingPoint(
        tripId: String,
        name: String,
        address: String,
        pointEwkt: String
    ): Result<MeetingPointDto> {
        val rpcParams = buildJsonObject {
            put("p_trip_id", tripId)
            put("p_name", name)
            put("p_address", address)
            put("p_point", pointEwkt)
        }
        val rpcResult = runCatching {
            val response = postgrest.rpc("confirm_trip_meeting_point", rpcParams)
            runCatching { response.decodeAs<MeetingPointDto>() }
                .recoverCatching { response.decodeSingle<MeetingPointDto>() }
                .getOrThrow()
        }
        if (rpcResult.isSuccess) return rpcResult

        val rpcMsg = rpcResult.exceptionOrNull()?.message.orEmpty()
        val missingRpc = rpcMsg.contains("PGRST202", ignoreCase = true) ||
            rpcMsg.contains("Could not find the function", ignoreCase = true)
        if (!missingRpc) {
            return Result.failure(
                rpcResult.exceptionOrNull()
                    ?: IllegalStateException("Não foi possível confirmar o ponto de reencontro.")
            )
        }

        // Fallback compatível caso o schema ainda não tenha a RPC confirm_trip_meeting_point publicada
        return runCatching {
            val inserted = postgrest.from("meeting_points")
                .insert(
                    MeetingPointDto(
                        tripId = tripId,
                        name = name,
                        address = address,
                        point = pointEwkt
                    )
                ) {
                    select()
                }
                .decodeSingle<MeetingPointDto>()

            inserted.id?.let { mpId ->
                runCatching {
                    postgrest.from("trips")
                        .update(
                            {
                                set("selected_meeting_point_id", mpId)
                            }
                        ) {
                            filter {
                                eq("id", tripId)
                            }
                        }
                }
            }
            inserted
        }
    }

    /**
     * Limpa o ponto de reencontro ativo da viagem no Supabase (`selected_meeting_point_id = null`).
     */
    suspend fun clearSelectedMeetingPoint(tripId: String): Result<Unit> {
        val rpcParams = buildJsonObject {
            put("p_trip_id", tripId)
        }
        val rpcResult = runCatching {
            postgrest.rpc("clear_trip_meeting_point", rpcParams)
            Unit
        }
        if (rpcResult.isSuccess) return rpcResult

        val rpcMsg = rpcResult.exceptionOrNull()?.message.orEmpty()
        val missingRpc = rpcMsg.contains("PGRST202", ignoreCase = true) ||
            rpcMsg.contains("Could not find the function", ignoreCase = true)
        if (!missingRpc) {
            return Result.failure(
                rpcResult.exceptionOrNull()
                    ?: IllegalStateException("Não foi possível remover o ponto de reencontro.")
            )
        }

        return runLogged("clearSelectedMeetingPointFallback") {
            postgrest.from("trips")
                .update(
                    buildJsonObject {
                        put("selected_meeting_point_id", JsonNull)
                    }
                ) {
                    filter {
                        eq("id", tripId)
                    }
                }
            Unit
        }
    }

    /**
     * Busca um ponto de reencontro específico pelo ID.
     */
    suspend fun getMeetingPointById(meetingPointId: String): Result<MeetingPointDto?> {
        return runLogged("getMeetingPointById") {
            postgrest.from("meeting_points")
                .select {
                    filter {
                        eq("id", meetingPointId)
                    }
                }
                .decodeSingleOrNull<MeetingPointDto>()
        }
    }

    /**
     * Busca o ponto de reencontro mais recente registrado na viagem.
     */
    suspend fun getLatestMeetingPointForTrip(tripId: String): Result<MeetingPointDto?> {
        return runLogged("getLatestMeetingPointForTrip") {
            postgrest.from("meeting_points")
                .select {
                    filter {
                        eq("trip_id", tripId)
                    }
                    order("created_at", Order.DESCENDING)
                    limit(1)
                }
                .decodeSingleOrNull<MeetingPointDto>()
        }
    }

    /**
     * Atualiza o raio máximo de separação (`max_separation_meters`) no banco PostGIS.
     */
    suspend fun updateMaxSeparationMeters(tripId: String, maxSeparationMeters: Double): Result<Unit> {
        return runLogged("updateMaxSeparationMeters") {
            postgrest.from("trips")
                .update(
                    {
                        set("max_separation_meters", maxSeparationMeters)
                    }
                ) {
                    filter {
                        eq("id", tripId)
                    }
                }
        }
    }

    /**
     * Atualiza o status da viagem (`ACTIVE`, `COMPLETED`, `CANCELLED`).
     */
    suspend fun updateTripStatus(tripId: String, status: String): Result<Unit> {
        return runLogged("updateTripStatus") {
            postgrest.from("trips")
                .update(
                    {
                        set("status", status)
                    }
                ) {
                    filter {
                        eq("id", tripId)
                    }
                }
        }
    }

    /**
     * Lista o histórico real de viagens criadas ou participadas pelo usuário no Supabase.
     */
    suspend fun getUserTrips(userId: String): Result<List<TripDto>> {
        return runLogged("getUserTrips") {
            val createdTrips = postgrest.from("trips")
                .select {
                    filter {
                        eq("creator_id", userId)
                    }
                    order("created_at", Order.DESCENDING)
                }
                .decodeList<TripDto>()

            val participations = postgrest.from("participants")
                .select {
                    filter {
                        eq("user_id", userId)
                    }
                }
                .decodeList<ParticipantDto>()

            val joinedIds = participations.map { it.tripId }.distinct()
            val joinedTrips = if (joinedIds.isNotEmpty()) {
                postgrest.from("trips")
                    .select {
                        filter {
                            isIn("id", joinedIds)
                        }
                        order("created_at", Order.DESCENDING)
                    }
                    .decodeList<TripDto>()
            } else {
                emptyList()
            }

            (createdTrips + joinedTrips)
                .distinctBy { it.id ?: it.inviteCode }
                .sortedByDescending { it.createdAt.orEmpty() }
        }
    }

    /**
     * Atualiza o perfil do participante na sala ativa em tempo real.
     */
    suspend fun updateParticipantProfile(
        participantId: String,
        displayName: String,
        vehicleLabel: String,
        role: String
    ): Result<Unit> {
        return runLogged("updateParticipantProfile") {
            postgrest.from("participants")
                .update(
                    {
                        set("display_name", displayName)
                        set("vehicle_or_status_label", vehicleLabel)
                        set("role", role)
                    }
                ) {
                    filter {
                        eq("id", participantId)
                    }
                }
        }
    }

    /**
     * Publica um aviso rápido ou marco de chegada em tempo real via `participants` e registra em `trip_quick_signals`.
     */
    suspend fun publishParticipantQuickStatus(
        tripId: String,
        participantId: String,
        senderName: String,
        encodedVehicleLabel: String,
        signalType: String?
    ): Result<Unit> {
        val participantResult = runLogged("publishParticipantQuickStatus") {
            postgrest.from("participants")
                .update(
                    {
                        set("vehicle_or_status_label", encodedVehicleLabel)
                    }
                ) {
                    filter {
                        eq("id", participantId)
                    }
                }
            Unit
        }

        if (!signalType.isNullOrBlank()) {
            runCatching {
                postgrest.from("trip_quick_signals")
                    .insert(
                        buildJsonObject {
                            put("trip_id", tripId)
                            put("participant_id", participantId)
                            put("sender_name", senderName)
                            put("signal_type", signalType)
                        }
                    )
            }
        }

        return participantResult
    }

    /**
     * Salva ou atualiza o perfil persistente do usuário na tabela `user_profiles`.
     */
    suspend fun upsertUserProfile(profile: UserProfileDto): Result<Unit> {
        return runLogged("upsertUserProfile") {
            postgrest.from("user_profiles")
                .upsert(profile) {
                    onConflict = "user_id"
                }
        }
    }

    /**
     * Recupera o perfil persistente do usuário na tabela `user_profiles`.
     */
    suspend fun getUserProfile(userId: String): Result<UserProfileDto?> {
        return runLogged("getUserProfile") {
            postgrest.from("user_profiles")
                .select {
                    filter {
                        eq("user_id", userId)
                    }
                }
                .decodeSingleOrNull<UserProfileDto>()
        }
    }

    /**
     * Executa a função geoespacial `check_trip_separation` no PostGIS (ST_Distance e ST_DWithin)
     * e retorna a lista de participantes que excederam o limite configurado de separação.
     */
    suspend fun checkTripSeparation(
        tripId: String,
        leaderParticipantId: String
    ): Result<List<SeparationCheckResultDto>> {
        return runLogged("checkTripSeparation") {
            val params = buildJsonObject {
                put("p_trip_id", tripId)
                put("p_leader_participant_id", leaderParticipantId)
            }
            postgrest.rpc("check_trip_separation", params)
                .decodeList<SeparationCheckResultDto>()
        }
    }

    /**
     * Escuta em tempo real (WebSocket Supabase Realtime) qualquer alteração nas posições,
     * participantes, dados da viagem ou pontos de reencontro da sala ativa.
     */
    fun observeTripRealtimeChanges(tripId: String): Flow<Unit> = channelFlow {
        if (!SupabaseConfig.isConfigured || tripId.isBlank() || tripId.startsWith("trip-")) {
            return@channelFlow
        }

        val seq = ++realtimeChannelSeq
        val channel = SupabaseConfig.realtime.channel("trip-sync-$tripId-$seq")

        val locationsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "participant_locations"
            filter("trip_id", FilterOperator.EQ, tripId)
        }
        val participantsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "participants"
            filter("trip_id", FilterOperator.EQ, tripId)
        }
        val tripFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "trips"
            filter("id", FilterOperator.EQ, tripId)
        }
        val meetingPointsFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
            table = "meeting_points"
            filter("trip_id", FilterOperator.EQ, tripId)
        }

        try {
            coroutineScope {
                launch(start = CoroutineStart.UNDISPATCHED) {
                    locationsFlow.collect { trySend(Unit) }
                }
                launch(start = CoroutineStart.UNDISPATCHED) {
                    participantsFlow.collect { trySend(Unit) }
                }
                launch(start = CoroutineStart.UNDISPATCHED) {
                    tripFlow.collect { trySend(Unit) }
                }
                launch(start = CoroutineStart.UNDISPATCHED) {
                    meetingPointsFlow.collect { trySend(Unit) }
                }

                // Aguarda os callbackFlows registrarem os filtros Postgres na estrutura do canal antes do join
                delay(50L)
                runLogged("realtimeConnect") { SupabaseConfig.realtime.connect() }
                runLogged("realtimeSubscribe") { channel.subscribe() }
            }
        } finally {
            withContext(NonCancellable) {
                runLogged("realtimeUnsubscribe") { channel.unsubscribe() }
                runLogged("realtimeRemoveChannel") { SupabaseConfig.realtime.removeChannel(channel) }
            }
        }
    }
}
