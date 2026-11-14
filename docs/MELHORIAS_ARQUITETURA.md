# Let's Drive — Auditoria de Arquitetura e Melhorias Críticas

> Revisão feita sobre o commit `7657c0f` (branch `main`).
> Escopo: `composeApp/src/**`, `supabase/schema.sql`, comparando com a especificação original do projeto (Seções 3, 4, 5 e 7).

## Resumo Executivo

O app **compila nas 3 plataformas** e a base está bem encaminhada: KMP com `expect/actual` organizado, PostGIS com índice `GIST` e `ST_DWithin`, OSRM real, notificações nativas e QR Code próprio.
Porém, há problemas que **quebram o funcionamento real com vários celulares** ou **violam requisitos obrigatórios da especificação (privacidade e segurança)**. Eles estão abaixo, ordenados por severidade.

| # | Problema | Severidade | Impacto |
|---|---|---|---|
| 1 | Banco totalmente aberto (RLS `using (true)`) e identidade falsificável | 🔴 Crítico | Qualquer pessoa com a anon key lê a localização de **todos** os usuários |
| 2 | Localização **simulada** é enviada ao grupo como se fosse real | 🔴 Crítico | Amigos veem posição falsa (Maceió) quando não há GPS/permissão |
| 3 | Permissão de GPS concedida só funciona após reabrir o app | 🔴 Crítico | Na 1ª execução o app nunca usa o GPS real |
| 4 | "Tempo real" é *polling* sequencial (5 requisições a cada 2,5 s) e `updated_at` nunca atualiza | 🔴 Crítico | Lentidão, consumo de bateria/dados, impossível saber se a posição está desatualizada |
| 5 | Criar/entrar em sala falha em silêncio | 🔴 Crítico | Código colide (só 9.000 combinações), código inválido abre mapa vazio sem erro |
| 6 | Nominatim chamado a cada tecla e sem `User-Agent` | 🟠 Alto | IP/app bloqueado pelo OpenStreetMap → busca de destino para de funcionar |
| 7 | `TripStateHolder` "God Class" (1.830 linhas) com dados fictícios embutidos | 🟠 Alto | Difícil manter/testar; dados falsos aparecem para usuários reais |
| 8 | Mapa sem base cartográfica real (só grade + litoral fixo) | 🟠 Alto | Não atende Seção 3.1.3 / 4.2 (mapa de serviço externo) |
| 9 | Ponto de reencontro calculado por geometria simples, não por rota | 🟠 Alto | Ponto pode cair no mar/fora de estrada; ETAs irreais (Seção 3.1.5) |
| 10 | Ponto de encontro e "parar de compartilhar" não são sincronizados | 🟠 Alto | Cada celular vê um estado diferente; violação de privacidade (Seção 7) |
| 11 | Convite por link/QR não abre o app; "ler QR" lê a área de transferência | 🟠 Alto | Fluxo de convite da Seção 3.1.1 não funciona de ponta a ponta |
| 12 | Credenciais Supabase digitadas pelo usuário final | 🟡 Médio | UX ruim e risco de configuração errada |
| 13 | Sem testes, erros engolidos por `getOrNull()` | 🟡 Médio | Bugs invisíveis |

---

## 🔴 1. Segurança e privacidade do banco (RLS aberta)

### Problema
- Em [schema.sql](../supabase/schema.sql) **todas** as políticas usam `using (true)` / `with check (true)`: qualquer cliente com a *anon key* (que vai embutida no app) pode **ler, alterar e apagar** localizações, viagens e participantes de qualquer pessoa.
- `check_trip_separation` é `security definer` sem checar se quem chama participa da viagem.
- O `user_id`/`creator_id` vem de um UUID gerado no próprio celular (`getOrCreateUserId()` em `TripStateHolder.kt`), não de `auth.uid()` — qualquer um pode se passar por outro usuário.
- Sem Supabase configurado, o login "aceita qualquer e-mail/senha" (`loginWithEmail` → modo local).

A especificação exige: *"Restrict location visibility to authorized members of the same trip"* (3.1.2) e *"Database policies and authentication should be configured before real user data is used"* (5.3).

### Como corrigir
1. **Sempre ter um usuário autenticado** (mesmo sem cadastro) usando *Anonymous Sign-In* do Supabase (habilitar em *Authentication → Providers → Anonymous*):
   ```kotlin
   // AuthRepository.kt
   suspend fun ensureSession() = runCatching {
       if (auth.currentSessionOrNull() == null) auth.signInAnonymously()
   }
   ```
   E em `getOrCreateUserId()` usar **somente** `auth.currentUserOrNull()!!.id` (remover o UUID local).
2. **IDs preenchidos pelo banco**, não pelo cliente:
   ```sql
   alter table public.trips        alter column creator_id set default auth.uid();
   alter table public.participants alter column user_id    set default auth.uid();
   ```
3. **Função auxiliar de pertencimento + políticas reais:**
   ```sql
   create or replace function public.is_trip_member(p_trip_id uuid)
   returns boolean language sql stable security definer set search_path = public as $$
     select exists (select 1 from participants where trip_id = p_trip_id and user_id = auth.uid());
   $$;

   -- Apagar todas as políticas "using (true)" e recriar:
   create policy trips_select on trips for select
     using (creator_id = auth.uid() or is_trip_member(id));
   create policy trips_insert on trips for insert
     with check (creator_id = auth.uid());
   create policy trips_update on trips for update
     using (creator_id = auth.uid());                       -- só o criador conclui/cancela

   create policy participants_select on participants for select using (is_trip_member(trip_id));
   create policy participants_insert on participants for insert with check (user_id = auth.uid());
   create policy participants_update on participants for update using (user_id = auth.uid());
   create policy participants_delete on participants for delete using (user_id = auth.uid());

   create policy locations_select on participant_locations for select using (is_trip_member(trip_id));
   create policy locations_write  on participant_locations for all
     using (participant_id in (select id from participants where user_id = auth.uid()))
     with check (participant_id in (select id from participants where user_id = auth.uid()));

   create policy profiles_rw on user_profiles for all
     using (user_id = auth.uid()) with check (user_id = auth.uid());
   ```
4. **Entrar por código sem expor a tabela `trips`:** como o usuário ainda não é membro, crie uma RPC que valida o código e já insere o participante:
   ```sql
   create or replace function public.join_trip_by_code(p_code text, p_name text, p_label text, p_role text)
   returns participants language plpgsql security definer set search_path = public as $$
   declare v_trip trips; v_part participants;
   begin
     select * into v_trip from trips where invite_code = upper(p_code) and status = 'ACTIVE';
     if not found then raise exception 'TRIP_NOT_FOUND'; end if;
     insert into participants (trip_id, user_id, display_name, vehicle_or_status_label, role)
     values (v_trip.id, auth.uid(), p_name, p_label, p_role)
     on conflict (trip_id, user_id) do update set display_name = excluded.display_name
     returning * into v_part;
     return v_part;
   end $$;
   ```
5. Em `check_trip_separation`, adicionar no início: `where is_trip_member(p_trip_id)` (ou trocar para `security invoker`).
6. Remover o "login local que aceita qualquer senha"; sem backend, mostrar claramente "Modo demonstração".

---

## 🔴 2. Localização simulada enviada como real

### Problema
Em [PlatformLocationTracker.android.kt](../composeApp/src/androidMain/kotlin/com/letsdrive/app/data/location/PlatformLocationTracker.android.kt) e [PlatformLocationTracker.ios.kt](../composeApp/src/iosMain/kotlin/com/letsdrive/app/data/location/PlatformLocationTracker.ios.kt), quando não há GPS, um `fallbackJob` **inventa** coordenadas andando de Maceió à Praia da Palma a 84 km/h. Além disso, quando o aparelho não informa velocidade, usa valores fixos (`68`, `72`, `75`).
Em `startRealtimeLocationAndGeospatialLoop()` (`TripStateHolder.kt`) esses pontos falsos são enviados ao Supabase (`tripRepo.updateLocation`) **sem checar `isHardwareGps`** — os amigos veem uma posição que não existe. A Seção 7 exige: *"clearly indicate when location data is outdated or unavailable"*.

### Como corrigir
1. Trocar o retorno do tracker por um estado explícito:
   ```kotlin
   // commonMain/PlatformLocationTracker.kt
   sealed interface LocationState {
       data object PermissionDenied : LocationState
       data object ProviderDisabled : LocationState
       data object Searching : LocationState                 // aguardando 1º fix
       data class Fix(val sample: LocationSample) : LocationState
   }
   data class LocationSample(val coordinates: LatLng, val speedKmh: Int?, val accuracyMeters: Float, val timestampMs: Long)
   ```
2. **Remover o `fallbackJob`** das implementações Android/iOS; velocidade desconhecida = `null`.
3. A simulação, se desejada para apresentação, vira um `FakeLocationTracker` separado, ativado só por um *toggle* "Modo Demonstração" e **nunca** enviado ao Supabase.
4. No loop de sincronização: `if (state is LocationState.Fix && state.sample.accuracyMeters < 100) uploadLocation(...)`.
5. Na UI: banner "GPS indisponível" / "Permissão negada — toque para abrir Ajustes".

---

## 🔴 3. GPS só funciona após reabrir o app

### Problema
`MainActivity` pede a permissão **depois** de `setContent { App() }` ser montado; o `TripStateHolder` (criado no `App()`) já chamou `observeLocationUpdates()` sem permissão. O `callbackFlow` simplesmente não registra o listener e cai no `fallbackJob` para sempre — o callback do `locationPermissionLauncher` está vazio.
No iOS, `requestWhenInUseAuthorization()` é chamado, mas a mudança de autorização (`locationManagerDidChangeAuthorization`) não é tratada.

### Como corrigir
1. Criar um `StateFlow` de permissão compartilhado:
   ```kotlin
   // commonMain
   expect object LocationPermission { val granted: StateFlow<Boolean>; fun request() }
   ```
   - **Android:** no callback do `registerForActivityResult`, chamar `LocationPermission.update(AndroidLocationHolder.hasLocationPermission())`.
   - **iOS:** implementar `locationManagerDidChangeAuthorization` no delegate e atualizar o flow.
2. No state holder, reiniciar o rastreamento quando a permissão mudar:
   ```kotlin
   LocationPermission.granted
       .flatMapLatest { ok -> if (ok) tracker.observe(2500) else flowOf(LocationState.PermissionDenied) }
       .onEach(::onLocationState)
       .launchIn(scope)
   ```
3. (Android) Preferir `FusedLocationProviderClient` (Google Play Services), que a própria especificação cita (4.1): fixa mais rápido e gasta menos bateria.

---

## 🔴 4. Sincronização por *polling* e dados desatualizados

### Problema
- A cada amostra de GPS (2,5 s), **dentro do mesmo `collect`**, o app faz em sequência: `updateLocation` + `getTripParticipants` + `getTripLocations` + `checkTripSeparation` + `getTripById` = **5 requisições HTTP**. Se a rede estiver lenta, o `collect` trava e as amostras de GPS se acumulam.
- O módulo **Realtime** está instalado e o `schema.sql` publica as tabelas, mas **não é usado** (`observeTripLocations` também é polling).
- `participant_locations.updated_at` tem `default now()` — só é preenchido no `INSERT`. Como o app faz `upsert`, o valor **nunca muda**. E `lastUpdatedSecondsAgo` é fixo em `2`. Logo, é impossível mostrar "posição desatualizada há 3 min".

### Como corrigir
1. **Trigger de `updated_at`:**
   ```sql
   create or replace function public.touch_updated_at() returns trigger language plpgsql as $$
   begin new.updated_at = now(); return new; end $$;
   create trigger trg_locations_touch before insert or update on public.participant_locations
     for each row execute function public.touch_updated_at();
   ```
2. **Separar upload e download em coroutines independentes:**
   - *Upload*: `locationFlow.filterIsInstance<Fix>().sample(3000).collect { repo.updateLocation(it) }` (com `conflate()` para descartar amostras antigas).
   - *Download*: canal Realtime:
   ```kotlin
   // TripRemoteRepository.kt
   fun locationChanges(tripId: String): Flow<ParticipantLocationDto> {
       val channel = SupabaseConfig.realtime.channel("trip-$tripId")
       return channel.postgresChangeFlow<PostgresAction>(schema = "public") {
           table = "participant_locations"
           filter("trip_id", FilterOperator.EQ, tripId)
       }.mapNotNull { action ->
           when (action) {
               is PostgresAction.Insert -> action.decodeRecord<ParticipantLocationDto>()
               is PostgresAction.Update -> action.decodeRecord<ParticipantLocationDto>()
               else -> null
           }
       }.onStart { channel.subscribe() }
        .onCompletion { channel.unsubscribe() }
   }
   ```
   Fazer o mesmo para `participants` (entradas/saídas) e `trips` (limite e status).
3. **Separação calculada no banco só quando necessário** (ex.: a cada 10 s ou quando chega uma posição nova), não a cada tick.
4. Calcular `lastUpdatedSecondsAgo = now - updated_at` e exibir "⚠ sem sinal há X min" quando > 60 s (Seção 4.3).
5. **Retenção de dados** (Seção 5.3 — "should not be retained longer than necessary"): ao concluir/cancelar a viagem, apagar `participant_locations` daquela viagem (trigger `after update of status on trips`).

---

## 🔴 5. Criar/entrar em sala falha em silêncio

### Problema (em `TripStateHolder.kt`)
- `confirmDestinationAndGenerateRoom`: o código é `"#AB12" + Random(1000..9999)` → **só 9.000 códigos**. Como `invite_code` é `unique`, uma colisão faz o `insert` falhar, o erro é descartado por `getOrNull()` e o anfitrião vê a sala "criada" que **não existe** no banco.
- `joinTripWithCode`: a tela muda para `SHARED_MAP` **antes** de verificar o código. Se não existir, o usuário fica num mapa vazio sem nenhum aviso. Não verifica se a viagem está `ACTIVE`.
- `finishCurrentTrip`: **qualquer participante** muda o status da viagem para `COMPLETED/CANCELLED` para todo o grupo.

### Como corrigir
1. **Gerador de código robusto** (8 caracteres, sem caracteres ambíguos ≈ 1 trilhão de combinações) + *retry*:
   ```kotlin
   private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
   fun newInviteCode() = "#" + (1..8).map { ALPHABET.random() }.joinToString("")

   suspend fun createTripWithRetry(base: TripDto): Result<TripDto> {
       repeat(3) {
           val r = tripRepo.createTrip(base.copy(inviteCode = newInviteCode()))
           if (r.isSuccess) return r
       }
       return Result.failure(IllegalStateException("Não foi possível criar a sala"))
   }
   ```
2. **Estado de operação explícito na UI:**
   ```kotlin
   sealed interface RoomOpState { data object Idle; data object Loading; data class Error(val msg: String) }
   ```
   Só navegar para `ROOM_CREATED`/`SHARED_MAP` em caso de sucesso; em erro, mostrar *Snackbar* ("Código não encontrado ou viagem encerrada").
3. Usar a RPC `join_trip_by_code` (item 1), que já valida `status = 'ACTIVE'`.
4. **Concluir/Cancelar:** se `creatorId == meuId` → atualiza status da viagem; senão → apenas "Sair da viagem" (apaga o próprio participante). A política RLS `trips_update` do item 1 garante isso no servidor.

---

## 🟠 6. Nominatim: risco de bloqueio

### Problema
- [HomeAndSetupScreens.kt](../composeApp/src/commonMain/kotlin/com/letsdrive/app/ui/screens/HomeAndSetupScreens.kt#L594-L600): o `LaunchedEffect(destination, origin, extraStop, ...)` dispara **a cada tecla** `searchPlaces` + até 3 geocodificações + 1 rota OSRM.
- O `HttpClient()` em [RouteSearchService.kt](../composeApp/src/commonMain/kotlin/com/letsdrive/app/data/location/RouteSearchService.kt) não envia `User-Agent` próprio (no Android vai `okhttp/x.y`).
- A [política de uso do Nominatim](https://operations.osmfoundation.org/policies/nominatim/) exige `User-Agent` identificando o app, **máx. 1 req/s** e desencoraja *autocomplete*. Violação = bloqueio do IP.
- A tela (UI) instancia `RouteSearchService` e chama a rede diretamente (quebra de camadas).

### Como corrigir
1. Cliente HTTP único com UA e timeout:
   ```kotlin
   val httpClient = HttpClient {
       install(HttpTimeout) { requestTimeoutMillis = 10_000 }
       defaultRequest { header(HttpHeaders.UserAgent, "LetsDrive/1.0 (contato@seudominio.com)") }
   }
   ```
2. **Debounce** de 600 ms e mínimo 3 caracteres, movendo a busca para o state holder:
   ```kotlin
   queryFlow.debounce(600).filter { it.length >= 3 }.distinctUntilChanged()
       .mapLatest { routeSearchService.searchPlaces(it) }
   ```
3. Calcular a rota OSRM **apenas** quando origem e destino forem *selecionados* (não durante a digitação).
4. Para autocomplete, considerar **Photon** (`https://photon.komoot.io/api?q=`) — é baseado em OSM e feito para *type-ahead* — ou LocationIQ/MapTiler (free tier com chave).
5. O servidor público do OSRM (`router.project-osrm.org`) é apenas demonstração; para produção, usar OpenRouteService (free tier com chave) ou hospedar OSRM.

---

## 🟠 7. `TripStateHolder` monolítico com dados fictícios

### Problema
- 1.830 linhas misturando autenticação, sessão de viagem, GPS, sincronização, histórico, notificações e perfil.
- `buildTripState(...)` reconstrói a viagem inteira a cada tick com ~20 parâmetros e 15 variáveis `private var cached...` mutáveis fora do `StateFlow` → condições de corrida entre coroutines.
- Dados de exemplo em produção: histórico `h1…h7` com endereços de Maceió, código `#AB12CD34`, usuário `"Caio"`, veículo `"Fiat Uno"`, coordenadas fixas `(-9.6498, -35.7089)` usadas como "localização atual" padrão.
- Criado com `remember { TripStateHolder() }` no `App()` e com `CoroutineScope` próprio que **nunca é cancelado**.

### Como corrigir
Dividir por responsabilidade (a dependência `lifecycle-viewmodel` multiplataforma **já está no projeto**):

```text
state/
 ├── AuthViewModel.kt          # login, cadastro, sessão, perfil
 ├── TripSessionViewModel.kt   # criar/entrar/sair, participantes, alerta, ponto de encontro
 └── HistoryViewModel.kt       # histórico
domain/
 ├── LocationSyncService.kt    # upload throttled + Realtime download
 ├── SeparationDetector.kt     # regra de negócio pura (testável)
 └── MeetingPointPlanner.kt    # item 9
data/
 └── repositories existentes
```
- Usar `viewModel { TripSessionViewModel(...) }` (Compose) em vez de `remember`, garantindo `viewModelScope` cancelado corretamente.
- Estado imutável único: `data class TripSessionState(val trip: Trip?, val me: Participant?, val peers: List<Participant>, val alert: RouteSeparationAlert?, val op: RoomOpState)`; atualizar sempre via `_state.update { }`.
- `currentTrip: Trip?` (nulo quando não há viagem) em vez de uma viagem falsa padrão.
- Remover todos os dados *seed*; telas vazias exibem *empty state* ("Nenhuma viagem ainda").
- Injeção de dependências simples (construtor) ou **Koin** para trocar `FakeLocationTracker`/repositórios em testes.

---

## 🟠 8. Mapa sem base cartográfica real

### Problema
[InteractiveRoadMapCanvas.kt](../composeApp/src/commonMain/kotlin/com/letsdrive/app/ui/components/InteractiveRoadMapCanvas.kt) desenha uma grade de latitude/longitude e um polígono de "oceano" fixo, sem ruas reais. A projeção Web Mercator está correta, mas fora de Maceió o mapa fica sem contexto. A especificação (3.1.3 / 4.2 / 5.4) pede um **serviço de mapas externo**.

### Como corrigir (duas opções)
- **Opção A (recomendada): MapLibre Compose** — mapa vetorial nativo em Android e iOS (Web experimental), gratuito com tiles da OpenFreeMap:
  ```kotlin
  // build.gradle.kts (commonMain)
  implementation("org.maplibre.compose:maplibre-compose:<versão>")

  MaplibreMap(
      baseStyle = BaseStyle.Uri("https://tiles.openfreemap.org/styles/liberty"),
      cameraState = rememberCameraState(...)
  ) {
      // GeoJsonSource da rota OSRM + LineLayer; CircleLayer/SymbolLayer para participantes
  }
  ```
  Manter o canvas atual apenas como *fallback* offline.
- **Opção B (menor mudança):** desenhar *raster tiles* `z/x/y` por baixo do canvas atual (a matemática de Mercator já existe), carregando as imagens com Ktor + cache. Usar um provedor que permita uso em app (MapTiler/Stadia free tier) — os tiles de `tile.openstreetmap.org` têm política restritiva para apps — e exibir a atribuição "© OpenStreetMap contributors".

---

## 🟠 9. Ponto de reencontro não usa rotas

### Problema
`GeoSpatialCalculator.computeConvergenceMeetingPoint` faz o ponto médio entre dois carros e avança 45% em direção ao destino em **linha reta**. Pode cair no mar, num bairro sem saída ou atrás de um dos carros. `estimateEtaMinutes` usa distância em linha reta com velocidade mínima forçada de 50 km/h. A especificação (3.1.5 e 5.4) exige: *"Meeting point calculations will rely on mapping and routing services"*.

### Como corrigir
1. **Escolher o ponto sobre a rota real** (a geometria OSRM já está em `trip.routeGeometry`):
   - Para cada participante, achar o índice do vértice mais próximo na polilinha (`nearestIndex`).
   - Pegar `ahead = max(nearestIndex de todos) + offset` (alguns km à frente de quem está mais adiantado) — assim ninguém precisa voltar.
2. **Ajustar a uma via/local seguro:** chamar OSRM `/nearest/v1/driving/{lon},{lat}` e, opcionalmente, buscar um posto/estacionamento próximo via Overpass API (`amenity=fuel` num raio de 2 km).
3. **ETAs reais com uma única chamada** OSRM *table*:
   ```
   GET /table/v1/driving/{p1};{p2};...;{meetingPoint}?sources=0;1;...&destinations=N&annotations=duration,distance
   ```
4. Persistir a sugestão (item 10) para todos verem o mesmo ponto.

---

## 🟠 10. Estado do grupo não sincronizado

### Problema
- `confirmMeetingPoint` só altera o estado **local**; `trips.selected_meeting_point_id` nunca é gravado e não existe tabela de pontos de encontro.
- `toggleLocationSharing(false)` só muda a UI: `participants.is_sharing_location` não é atualizado e a última posição continua visível para o grupo (Seção 7: *"Users must be able to stop sharing their locations"*).
- `isSeparated = isAlertActive` no upload grava no **próprio** participante o alerta de **outro** participante.

### Como corrigir
1. Nova tabela:
   ```sql
   create table public.meeting_points (
     id uuid primary key default gen_random_uuid(),
     trip_id uuid not null references trips(id) on delete cascade,
     name text not null,
     point geography(Point, 4326) not null,
     proposed_by uuid not null default auth.uid(),
     created_at timestamptz not null default now()
   );
   alter table public.trips add constraint fk_meeting
     foreign key (selected_meeting_point_id) references meeting_points(id) on delete set null;
   alter publication supabase_realtime add table public.meeting_points;
   ```
   Confirmar = inserir em `meeting_points` + atualizar `trips.selected_meeting_point_id`; todos recebem via Realtime.
2. Parar de compartilhar:
   ```kotlin
   tripRepo.setSharing(participantId, false)       // update participants set is_sharing_location = false
   tripRepo.deleteLocation(participantId)          // delete from participant_locations
   ```
   E a política `locations_select` deve filtrar `where p.is_sharing_location`.
3. Remover `is_separated` da tabela de localizações (o cálculo é relativo a quem observa) — ou calculá-lo no servidor via trigger em relação ao criador da viagem.

---

## 🟠 11. Convite por link/QR incompleto

### Problema
- O link gerado é `https://letsdrive.app/join/CODE`, domínio que o projeto não controla; não há `intent-filter` no [AndroidManifest.xml](../composeApp/src/androidMain/AndroidManifest.xml) nem *URL Types* no [Info.plist](../iosApp/iosApp/Info.plist).
- `consumeInitialInviteCodeFromLaunch()` retorna `null` no Android e iOS.
- "Escanear QR" no Android/iOS apenas lê a área de transferência.

### Como corrigir
1. Usar *custom scheme* `letsdrive://join/ABCD2345` no QR e no texto compartilhado (sem precisar de domínio):
   - **Android** (`AndroidManifest.xml`, dentro da `activity`):
     ```xml
     <intent-filter>
         <action android:name="android.intent.action.VIEW" />
         <category android:name="android.intent.category.DEFAULT" />
         <category android:name="android.intent.category.BROWSABLE" />
         <data android:scheme="letsdrive" android:host="join" />
     </intent-filter>
     ```
     Ler `intent?.data` em `onCreate`/`onNewIntent` e repassar para um `DeepLinkBus` (`MutableSharedFlow<String>`) consumido pelo ViewModel.
   - **iOS** (`Info.plist` → `CFBundleURLTypes` com `letsdrive`) e no `iOSApp.swift`: `.onOpenURL { url in DeepLinkBusKt.emit(url.absoluteString) }`.
2. Com isso, a **câmera nativa** do celular já lê o QR e abre o app — não é preciso implementar leitor. Se quiser leitor interno: ML Kit Barcode Scanning (Android) e `AVCaptureMetadataOutput` (iOS) via `expect/actual`.
3. Para links clicáveis no WhatsApp, enviar também o código em texto (o *custom scheme* nem sempre vira link).

---

## 🟡 12. Credenciais Supabase na tela de Configurações

### Problema
O usuário final precisa colar *Project URL* e *Anon Key* na tela de Configurações ([TripDetailScreens.kt](../composeApp/src/commonMain/kotlin/com/letsdrive/app/ui/screens/TripDetailScreens.kt#L400-L500)); por padrão o app roda em "modo local" com dados fictícios.

### Como corrigir
Injetar as credenciais em tempo de build com o plugin **BuildKonfig** (multiplataforma), lendo o `local.properties` (já ignorado no git):
```kotlin
// composeApp/build.gradle.kts
plugins { id("com.codingfeline.buildkonfig") version "<versão>" }
buildkonfig {
    packageName = "com.letsdrive.app"
    defaultConfigs {
        val props = java.util.Properties().apply { load(rootProject.file("local.properties").inputStream()) }
        buildConfigField(STRING, "SUPABASE_URL", props.getProperty("SUPABASE_URL", ""))
        buildConfigField(STRING, "SUPABASE_ANON_KEY", props.getProperty("SUPABASE_ANON_KEY", ""))
    }
}
```
```properties
# local.properties
SUPABASE_URL=https://xxxx.supabase.co
SUPABASE_ANON_KEY=eyJ...
```
`SupabaseConfig` passa a usar `BuildKonfig.SUPABASE_URL`. A tela de credenciais fica apenas em um menu "Desenvolvedor" (ou é removida). Lembrete: a *anon key* é pública por design — a proteção real é a RLS do item 1.

---

## 🟡 13. Qualidade: testes e tratamento de erros

### Problema
- Não existe `commonTest`; lógica pura (QR Reed-Solomon, parser EWKB/GeoJSON, Haversine, extração de código) não tem nenhum teste.
- Praticamente toda chamada remota termina em `runCatching { ... }.getOrNull()`, descartando o erro sem log nem aviso ao usuário.

### Como corrigir
1. Adicionar testes:
   ```kotlin
   // build.gradle.kts
   commonTest.dependencies { implementation(kotlin("test")); implementation(libs.kotlinx.coroutines.test) }
   ```
   Casos mínimos: `QrCodeEncoderTest` (comparar matriz com vetor de referência), `GeoSpatialCalculatorTest` (distância Maceió→Recife ≈ 200 km; parse `EWKT`, `GeoJSON`, `EWKB` hex), `InviteCodeTest`, `SeparationDetectorTest`.
   Rodar: `./gradlew :composeApp:allTests`.
2. Padronizar erros: repositórios retornam `Result`, o ViewModel converte em mensagem amigável no estado (`op = Error("Sem conexão")`), e um `Logger` simples (`expect fun logError(tag, t)` ou a lib **Kermit**) registra a exceção.

---

## Ordem sugerida de execução

```mermaid
flowchart LR
    A["1. RLS + Auth anônima"] --> B["5. Criar/entrar com erros e código robusto"]
    B --> C["2 + 3. GPS real, sem simulação, permissão reativa"]
    C --> D["4. Realtime + updated_at"]
    D --> E["10. Sincronizar ponto de encontro e pausa"]
    E --> F["6. Nominatim debounce + User-Agent"]
    F --> G["7. Quebrar TripStateHolder em ViewModels"]
    G --> H["9. Ponto de encontro por rota (OSRM table)"]
    H --> I["8. MapLibre"]
    I --> J["11. Deep links / 12. BuildKonfig / 13. Testes"]
```

| Fase | Itens | Resultado esperado |
|---|---|---|
| **Fase 1 — Funcionar com 2+ celulares de verdade** | 1, 2, 3, 5 | Sala criada/entrada confiável, GPS real, dados protegidos |
| **Fase 2 — Tempo real de verdade** | 4, 10, 6 | Atualizações instantâneas, indicador de dado desatualizado, busca estável |
| **Fase 3 — Qualidade e requisitos de mapa** | 7, 9, 8 | Código sustentável, ponto de encontro coerente, mapa real |
| **Fase 4 — Acabamento** | 11, 12, 13 | Convite por QR abre o app, configuração simples, testes automatizados |

