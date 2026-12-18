# Mercaderistas — Guía del repo

App Android de rutas para mercaderistas: Kotlin, Compose, Hilt, Room y WorkManager. El código manda sobre la documentación si difieren. Arquitectura vigente: `README.md` §3; el material anterior está en `docs/archive/`.

## Comandos

- Java no está en `PATH`. Si la ruta del JDK de abajo no existe (pasó el 2026-12), usar `JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home`. Anteponer siempre:
  `JAVA_HOME="$HOME/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home" ./gradlew <task>`
- Verificación estándar, en dos comandos para aislar carreras de tests:
  `JAVA_HOME="$HOME/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home" ./gradlew --no-parallel :app:testDebugUnitTest`
  y luego `JAVA_HOME="$HOME/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home" ./gradlew :app:assembleRelease`.
- Test enfocado: `JAVA_HOME="$HOME/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home" ./gradlew :app:testDebugUnitTest --tests "com.rutamercaderistas.viewmodel.RouteViewModelTest"`.
- Tests de dispositivo Compose: `:app:connectedDebugAndroidTest`; requieren un dispositivo/emulador conectado.
- Toolchain verificada: Gradle 9.6, AGP 9.4.0, Kotlin 2.4.20, Compose BOM 2026.09.00, Room 2.8.5, Paging 3.5.1, Hilt 2.60.1, KSP 2.3.9, Java 17.
- Este entorno no tiene `rg`; usar `grep`/Glob para búsquedas.

## Arquitectura (solo invariantes)

Capas y flujo de datos: `README.md` §3. Acá solo lo que no se puede romper:

- Único módulo `:app`; entrada `MainActivity`, aplicación Hilt `MercaderistasApp`.
- `domain/` es Kotlin puro: no importa Room, Android ni `data`/`ui`. Las entidades Room (`PromotionEntity`) se mapean a modelos de dominio (`Promotion`) en el repositorio (`toDomain()`/`toEntity()`); UI y ViewModels solo ven el modelo de dominio.
- Los ViewModels no reciben `Context`/`Application`: textos por `StringProvider` (`util/StringProvider.kt`, mockear `get(any(), *anyVararg())`), conectividad por `ConnectivityObserver`, avisos por `RutaHoyNotifier`, y el flujo de actualización por `UpdateGateway` (única frontera Android de `UpdateViewModel`; recibe por Hilt las clases `@Singleton` `ApkDownloader`, `UpdateChecker` y `UpdateInstallBus` —ya no son `object`; sus constantes y helpers puros viven en el `companion`— y delega en el `object` `InstalledVersion`; el receiver llega al bus por un `EntryPoint`). Las pantallas no construyen `PreferencesRepository`: usan `UiPrefsViewModel`.
- `DemoStockRepository` carga el snapshot de stock (~13k filas) de forma perezosa vía `StockSnapshotLoader`; `MercaderistasApp` lo precarga en `Dispatchers.IO`. No volver a leer/parsear stock dentro de un provider de Hilt ni con `runBlocking`.
- Archivos grandes de UI se parten por responsabilidad dentro del mismo paquete (`ui/screens/stock/Stock*.kt`, `LocaleCard.kt`, `EanSearch*.kt`, `SyncBanners.kt`); lo que cruza archivos es `internal`, no `private`.
- Lint: `./gradlew :app:lintDebug` corre en CI y solo falla con problemas nuevos; los previos viven en `app/lint-baseline.xml` (incluye 15 errores heredados: dependencias desactualizadas y `TrustAllX509TrustManager` dentro de POI, que no es código propio). No regenerar el baseline para esconder un problema nuevo.
- Estado de pantalla: ViewModels + `StateFlow`; Compose recolecta con `collectAsStateWithLifecycle()`.
- `AppDatabase` NO tiene `fallbackToDestructiveMigration`: todo cambio de esquema exige `Migration` explícita (plantilla: `MIGRATION_4_5`).
- Navegación con `LiquidGlassNavigationScaffold` (`ui/components/LiquidGlassNavigation.kt`): barra de vidrio flotante en Compact y riel en Medium/Expanded. Reemplaza a `NavigationSuiteScaffold`; `AppBottomBar` es legacy y solo se reutiliza `BottomBarKey`. `AppWindowWidth` centraliza Compact `<600dp`, Medium `<840dp` y Expanded.
- La barra flota sobre el contenido, así que el scaffold suma `BottomBarScrollInset` a `scrollBottomPadding` (copia de `LocalAppDimens`) cuando está visible. Las listas siguen usando `dimens.scrollBottomPadding`; no agregar padding manual ni condicionar el `NavHost` a la visibilidad de la barra.
- La barra/riel se ocultan en la ruta EAN con `AnimatedVisibility` y reaparecen al salir. No condicionar el `NavHost` a la visibilidad de la barra (se perdería el estado de navegación).

## Tests

- Capturas de Compose (`src/screenshotTest/`, plugin `com.android.compose.screenshot` alpha, requiere `android.experimental.enableScreenshotTest` en `gradle.properties` **y** `experimentalProperties` en `app/build.gradle`): reutilizan los `@Preview` de `main` (hechos `internal`). Referencias en `app/src/screenshotTestDebug/reference/`; regenerar con `:app:updateDebugScreenshotTest` y validar con `:app:validateDebugScreenshotTest`. No están en CI: las referencias se generaron en macOS y hay que confirmar que Linux rinde igual antes de exigirlas.

- Tests locales son JUnit4 + MockK + `kotlinx-coroutines-test`, sin Robolectric; no asumir `R.string` real en `src/test` y mockear `Context.getString()` cuando corresponda.
- `RouteViewModel` calcula parte del estado en `Dispatchers.Default`; `advanceUntilIdle()` no espera esos hilos reales. Usar el helper `awaitOnMain { ... }` de `RouteViewModelTest` después de `selectRoute`, `loadInitialData` y `setCurrentDay`.
- La suite puede producir `UncaughtExceptionsBeforeTest` por carreras globales de `Dispatchers.Main`; ejecutar con `--no-parallel` y repetir un test aislado antes de atribuirlo al cambio.
- `app/build.gradle` fuerza `forkEvery = 1` (un JVM por clase): Paging 3 usa hilos reales y `mockkStatic(Log)` dejaba residuos que envenenaban `UpdateViewModelTest`. No quitarlo; si un test flakea en suite pero pasa aislado, sospechar contaminación entre clases, no del cambio.
- La búsqueda EAN se resuelve entera en SQLite (`EanRankedSearch.kt`: `buildRankedSearch`, `buildBrowseSearch`, `buildBrandFacets`, `buildCajaFacets`, `buildCountSearch`): resultados, facetas de los chips y total comparten el mismo WHERE, y el ORDER BY termina en `p.id ASC` porque Room pagina con LIMIT/OFFSET. En la UI no se reagrupa ni se filtra en memoria: `buildEanRows` solo intercala encabezados contiguos de marca al navegar el catálogo (con texto de búsqueda la lista va plana, en el orden del ranking). En tests JVM: mockear `android.util.Log` con `mockkStatic` (Paging loguea vía Log), usar `paging-testing` (`asSnapshot()`) y cancelar `vm.viewModelScope` al final para evitar `UncompletedCoroutinesError`. El `Pager` debe crear un `PagingSource` nuevo en cada llamada al factory.
- `UpdateViewModelTest`/`UpdateIntegrationTest` arman un `UpdateGateway` real con `mockk<ApkDownloader>()`/`mockk<UpdateChecker>()` y un `UpdateInstallBus()` (la integración usa `UpdateChecker(url)` contra MockWebServer; no hay `mockkObject` de update), más `track(vm)` con cancel en `tearDown`, `awaitOnMain { ... }` (10s) y `awaitCoVerify { ... }` para verificaciones de mocks (los awaits de estado se cumplen trivialmente antes de que llegue al mock). Igual en `EanSearchViewModelTest` (`track` + cancel antes de `unmockkStatic`) y `RouteViewModelTest`.

## Sync del rutero

- URLs fuente están en `Constants.kt`: `DRIVE_EXPORT_URL` para el XLSX del rutero y `PROMOTIONS_CSV_URL` para promociones.
- `RuteroManager` serializa sync con `withSyncLock`, escribe a temporal, valida estructura, reemplaza atómicamente y luego `createIndex()` actualiza Room dentro de una transacción.
- `SyncViewModel` aplica automáticamente un Excel válido; no existe confirmación Aplicar/Cancelar. El hash SHA-256 y la hora de último sync se guardan solo después de indexar correctamente. No hay gate por ETag/HEAD (Google no lo rota de forma confiable y causaba falsos "sin cambios"); `headForETag` se eliminó, no reintroducirlo.
- Auto-sync al abrir: `MainActivity` llama `autoSyncIfStale(ruta)` una vez con la ruta ya seleccionada (throttle `AUTO_SYNC_MIN_INTERVAL_MS = 15min`, solo con internet y con un sync previo; silencioso si no hay cambios). `SyncWorker` (1h) persiste el mismo hash, salta reindex si no hay cambios y falla rápido ante Excel inválido (retry solo en red).
- El arranque frío usa `refreshIfStale()` para promos (throttle 12h); el pull-to-refresh y el post-sync fuerzan `refresh()`. La "Última revisión del Excel" se muestra en Ajustes (`KEY_LAST_SYNC_CHECK`, se escribe en manual/auto/worker).
- La validación estructural rechaza archivo vacío/sin rutas/campos esenciales; no convertir validaciones de filas en banners bloqueantes sin una petición explícita.
- Al cambiar el sync, preservar la recarga de la ruta activa y el cálculo del diff (agregados, eliminados, movidos, direcciones y marcas).

## Catálogo EAN

- Todos los assets `app/src/main/assets/ean*.xlsx` se combinan automáticamente; si el nombre no es obvio, agregarlo a `EAN_FILE_BRANDS` en `EanExcelParser.kt`.
- Al agregar/cambiar un asset EAN, incrementar `EAN_DATA_VERSION` para forzar la reimportación en instalaciones existentes y agregar una prueba del archivo/mapeo.
- Si la columna Marca trae un nombre distinto al visible (ej: `B FRESH`/`B.TAN` → `BWILD`), agregar alias en `BRAND_ALIASES` (se aplica al importar; sin reimport no llega a instalados).
- `img_flejes_barcode.png` es generado (EAN-13 `6969696969692`, JUMBO fuera de las barras): cualquier texto/logo SOBRE las barras lo vuelve ilegible para el lector. No restaurar `er.png`.
- Deduplicación: clave EAN, fallback SKU Cencosud; conserva la fila más completa y fusiona campos no vacíos. No perder ceros iniciales de códigos.
- Búsqueda: LIKE sobre las columnas normalizadas + ranking por tiers en SQL; no hay FTS5 (el sidecar `ean_product_fts` y su rebuild se eliminaron porque el catálogo ronda los 800 productos y el índice solo encarecía cada importación). No reintroducir FTS sin medir tamaño del catálogo y tiempo de importación.
- Filtros de marca/caja: los chips salen de facetas SQL (marca se cuenta sin su propio filtro, caja sin el suyo) y al tocarlos se re-consulta el Pager con el filtro en el WHERE; el "%d resultados" usa `buildCountSearch` (total real), no los ítems ya paginados.
- Sub-marcas de un proveedor: `BRAND_ALIASES` agrupa las submarcas bajo la marca del proveedor (JUMEX y SUPERZINGS → CASO Y CIA). Así el chip de marca, la búsqueda y el conteo las incluyen; la submarca sigue en la descripción, por eso "jumex"/"superzings" se siguen encontrando. Requiere subir `EAN_DATA_VERSION` para que instalados reimporten.
- Marcas dadas de baja: se excluyen en el import, nunca editando el Excel fuente. EAN: `EXCLUDED_BRANDS` en `EanExcelParser.kt` (CINNABON, BERRY SUR/"BERRYSUR"). Stock: `MARCAS_EXCLUIDAS` en `StockModels.kt`, aplicado en `DemoStockRepository` (cubre assets, URL y KPI One) y replicado en `tools/stock-sync.mjs`. Manual: la marca sale de `brandPages` y su página queda en `excludedBrandPages` para que no la absorba la marca anterior. Toda baja de marca exige subir `EAN_DATA_VERSION`.
- Rendimiento: ningún `Regex(...)` dentro de funciones que corren por ítem, por fila o por tecla — se declaran `private val` arriba del archivo. `normalizarStock` creaba un `Pattern` por llamada y con 13k items de stock bloqueó el hilo principal >5 s (ANR "Input dispatching timed out" al tocar la barra inferior, visto en `anr_*/traces` como `PatternNative.compileImpl` dentro de `DemoStockRepository`). Mismo criterio en `normalizeSearch`/`compactNorm`, `HighlightedText`, `MatchedBrandLine`, `RouteSearchBar`, `Extensions.normalizeMarca` y `eanTokens`.
- Marcas cubiertas: ver `EAN_FILE_BRANDS` + assets `ean*.xlsx` (fuente de verdad, no esta lista). Los Excel/CSV/PDF originales viven en `fuentes-locales/` (gitignored, con CI que lo verifica) y no se commitean salvo petición explícita.
- Enlace con Stock: el detalle de un SKU (módulo Stock) muestra su código de barras desde `ean_products` por `codCencosud = SKU` (`EanProductDao.eanPorSkuFlow`, prefiere `eanPrincipal` y cae a `codigoBarra`). El stock NO depende de haber abierto Cód. EAN: `EanCatalogSyncer.ensure()` importa si cambió `EAN_DATA_VERSION`, el hash de assets o hay filas sin normalizar. La consulta es `Flow`, así un catálogo reimportado con códigos nuevos actualiza el detalle abierto solo. Si el SKU no está catalogado, el detalle queda sin código y la imagen compartida va solo con SKU + stock: no inventar un código a partir del SKU. La ficha compartida (`StockShareImage.generateForStockItem`) calcula su alto según el contenido (≈1080×800 con código, 1080×530 sin código): no volver a fijar altos fijos — la versión de 1250 dejaba media tarjeta en blanco. El código se rasteriza al tamaño exacto de destino y con fondo transparente (sin escalarlo ni dejar el rectángulo blanco de zxing) para que las barras queden nítidas.

## Ofertas Jumbo y Novedades KPI One

Portadas desde `mercaderistaios` (donde nacieron). Se abren desde el menú ⋯ del header (rutas `OfertasRoute`/`NovedadesRoute`), no son pestañas: la barra ya tiene 6 y una 7ª no cabe. El ⋯ lleva un punto rojo si hay novedades pendientes. Las notificaciones abren la pantalla vía `MainActivity.EXTRA_DESTINO` (`AvisosLocales.DESTINO_*`).

- **Ofertas Jumbo** (`data/jumbo/`): se lee el payload RSC de jumbo.cl (`self.__next_f.push`) con `JumboParser`; `/jumbo-ofertas` da las marcas y `/busqueda?ft=<marca>&orderBy=OrderByBestDiscountDESC` las ofertas (3 marcas en paralelo, hasta 8 páginas). Usa su **propio** OkHttp (`JumboOfertasStore.clienteHttp()`): nunca el cliente de KPI One, que pega la cookie a cualquier request. Precios `CENCOSUD_CARD`/`PRIME_USER` no son públicos (solo etiqueta); la vigencia sale del nombre de la promo (`DDMMYYYY AL DDMMYYYY`). Un fallo parcial conserva lo anterior de esa marca (`marcasDesactualizadas`) en vez de borrarla. Reglas de auto-actualización (12 h, reintento 15 min, máx. 3) y avisos viven en `JumboOfertasRepository`; fixture y tests en `src/test/resources/jumbo_fixture.html`.
- **Novedades** (`data/novedades/`): `GET /api/circulares/novedades[?anteriores=1]` por `KpiOneClient.novedades()`. **Solo lectura: no llamar nunca `POST /api/circulares/:id/vista`** (marcaría "entendido" en KPI One). Adjuntos con `datosAdjunto`: la cookie solo viaja al host de KPI One. La primera revisión registra "conocidas" y no avisa; después se avisa de lo pendiente que no se conocía (id + versión). Tope de revisión 15 min.
- `ExtrasRefreshWorker` (1 h, `periodic_extras_refresh`) actualiza ambas con aviso local; cada una falla por separado sin reintentar.
- Canales: `ofertas_jumbo` y `novedades_kpi` (creados en `MercaderistasApp`). El permiso `POST_NOTIFICATIONS` se pide una vez, tras la primera descarga de Ofertas.
- Export de la ruta como imagen (`RouteExporter`): sin tope de alto; si el bitmap pasa de 96 MB se escala el canvas (no se corta). `cardHeight()` mide y dibuja: no duplicar esa cuenta.

## PDF de marcas

- El manual empaquetado está en `app/src/main/res/raw/manual_marcas.pdf` (107 páginas, MANUAL 4.0); `manual.4.0.pdf` en la raíz es fuente local no trackeada.
- `pdf/BrandReference.kt` contiene `brandPages` y calcula rangos con inicios ordenados/`knownBrandStarts`; nunca usar `page..page+PAGES_PER_BRAND` ni invadir la marca siguiente.
- Si una marca del Excel no coincide tras normalización, agregar alias en `brandPages` (ejemplo: MORETTA → MORETTA WINES).

## Compose y diseño

- Solo tema claro; Inter está empaquetada. Usar `MaterialTheme.colorScheme`, `.typography`, `.shapes` y `AppDimens`; no introducir `fontSize`/`fontWeight` ni colores crudos en nuevos composables.
- Vidrio 2026: reutilizar `GlassTint*`, `GlassShapes`, `GlassShadow*`, `Elevation.glass*` y el scaffold de `LiquidGlassNavigation`. El blur del fondo solo corre en API 31+ y se degrada al vidrio translúcido; no inventar blancos/alfas ad-hoc en pantallas.
- Header principal: `HeaderSection` colapsa con `HeaderCollapseState` (sigue al dedo, no usa tween de alto). El `nestedScroll` va en el `LazyVerticalGrid` de `DayContent`, no en el `Column` externo: así el gesto de bajar en el tope expande el header antes de que `PullToRefreshBox` lo consuma. Al cambiar de ruta se expande.
- Densidad primero: la interfaz debe mostrar mucha información; nunca agrandar tipografía para "mejorar diseño" (tracking más cerrado sí, tamaño no). Elevaciones nuevas usan tokens de `Elevation`.
- Contraste: `AccentGreen` como texto/icono sobre claro falla AA (2.2:1); para foreground usar `AccentGreenText` (≥4.5:1, verificado en `ContrastTest`). Los rellenos de marca siguen verdes.
- `touchMin = 48.dp`; no reducir targets interactivos para compactar la interfaz. Todo botón de acción pasa por `AppButton` (`ui/components/AppButton.kt`, variantes Filled/Tonal/Outlined/Text, altura 48 dp, `ComponentShapes.button`); no usar `Button`/`TextButton`/`OutlinedButton` directos. Las píldoras (`ComponentShapes.pill`) quedan para filtros, selección y navegación.
- La densidad visual se limita al equivalente lógico de 480dpi y la escala de fuente a 1.3x para conservar información en teléfonos con zoom alto.
- Scroll: aplicar insets una sola vez; el `Scaffold` reserva barra/sistema, las listas usan `scrollBottomPadding`, keys estables y `contentType`. No añadir `paddingBottom` arbitrario ni cambiar la altura del viewport durante el gesto.
- Overlays (`DropletToast`, badges flotantes): siempre hermanos en un `Box`, nunca hijos de un `Column` — un `fillMaxSize` dentro del `Column` le roba todo el alto a la lista con `weight` (lista en blanco sin crash).
- Motion: lo tocable/interrumpible usa springs de `MotionSprings` (default críticamente amortiguado; `bouncy()` solo con momentum de gesto); tweens solo para fades. Entrada y salida por el mismo camino (`IosModal`, banners con expand/shrink). Ninguna animación en loop sin gate de `LocalReducedMotionEnabled`. Feedback en press: `pressScale` + ripple por defecto (al pasar `interactionSource` a `clickable` hay que pasar también `indication = LocalIndication.current`).
- Si se modifica una lista, probar último elemento, texto largo, zoom alto, navegación gestual y navegación de tres botones.

## Actualizador de versiones

- Fuente: `releases/latest` de GitHub. Prefiere el APK de la ABI del teléfono (`app-arm64-v8a-release.apk` / `app-armeabi-v7a-release.apk`) y cae a `app-universal-release.apk`. Detección al abrir + worker periódico (4 h) + manual.
- **Todo el flujo vive dentro de la app**: no hay notificación de actualización ni diálogo. `UpdateViewModel.state` (`StateFlow`) es el único estado: Descargando(%), Lista para instalar, Instalando, Error (la tarjeta se oculta en Idle). La descarga corre en el ViewModel (sin WorkManager) y se puede cancelar desde la tarjeta. La instalación se inicia **solo** con "Instalar"/"Reintentar", con la app en primer plano y la confirmación estándar de Android. No usar `USER_ACTION_NOT_REQUIRED`: MIUI/HyperOS y Play Protect no lo respetan y dejan notificaciones pendientes. La sesión de PackageInstaller se persiste (`install_session_id`) y al arrancar se consultan las sesiones activas del paquete: si hay una, no se crea otra y la tarjeta muestra "Instalación pendiente" con Reintentar/Cancelar; `installApk` abandona las sesiones viejas antes de crear una nueva. Un arranque en frío nunca instala solo: `restoreState`/`restorePending` solo reconstruyen el estado. Al completarse la instalación el sistema mata el proceso; `UpdatePackageReplacedReceiver` (`ACTION_MY_PACKAGE_REPLACED`) intenta reabrir `MainActivity` sin notificaciones (best-effort: Android 10+ puede bloquear el arranque en background) y el siguiente arranque compara `versionCode`, limpia el pendiente y muestra "Actualizado". Al detectar el cambio de versión, `MercaderistasApp` deja `pending_upgrade_notice`; `MainActivity` muestra "Actualizado a X" una vez y, solo en ese arranque, restaura `last_main_tab` (se persiste al tocar la barra).
- Comparación de versiones en `AppVersion`: segmentos numéricos del tag contra `PackageInfo.versionName` (`InstalledVersion.read`), no strings ni decimales. Además el `versionCode` del release (`major*1000+minor`) debe ser estrictamente mayor que el instalado. Un tag idéntico a la versión instalada nunca se vuelve a ofrecer.
- Instalación con `PackageInstaller` + sesión y la confirmación estándar del sistema (default `USER_ACTION_REQUIRED`; no usar `USER_ACTION_NOT_REQUIRED`). `UpdateInstallReceiver` maneja `STATUS_PENDING_USER_ACTION` (abre la confirmación del instalador), éxito y error; `UpdateInstallBus` lo conecta con el ViewModel. No usar `ACTION_VIEW` genérico.
- Integridad antes de marcar "lista" y antes de instalar: tamaño real del asset (`assets[].size`), SHA-256 del CI (`SHA256SUMS.txt`, fallback `assets[].digest`), paquete, que el APK coincida exactamente con el `versionName`/`versionCode` anunciados, que sea más nuevo que lo instalado y **misma firma** (SHA-256 de certificados). Sin tamaño o SHA publicados no se ofrece.
- Si el APK descargado no corresponde al release o no es más nuevo, se borra y el tag se guarda en `rejected_update_tag`: no se vuelve a ofrecer (fin del bucle). `.part` está atado por `update.apk.part.meta` a URL/tamaño/hash/versión; nunca se reanuda con otro release. `cleanTempApk` conserva `update.apk` solo si sigue siendo más nuevo.
- **Incidente v12.51:** el tag `v12.51` se publicó compilado como `versionCode 12050`/`versionName 12.50`, así que la app (12050) volvía a ofrecer "12.51" y rechazaba el APK por no ser más nuevo. El CI ahora falla si el tag no coincide con `versionName` y `versionCode` (archivo Gradle y APK real). El release `v12.52` (12052) ya corrigió el flujo; a partir de ahí cada release sube el minor (v12.53, v12.54…).
- **Contexto del usuario:** al 2026-11-08 el usuario reportó el bucle con "12.51"; su instalada real era 12.50 (12050) porque el APK de ese tag salió con la versión vieja. No asumir versiones: confirmar `versionCode`/`versionName` instalados antes de diagnosticar.

## Release y Git

- La versión oficial es `versionCode`/`versionName` en `app/build.gradle`; cada release debe subir ambos y usar un tag `v*` nuevo. `./gradlew :app:bumpVersion` sube el minor y valida `versionCode == major*1000+minor` (falla si hay mismatch o si es `X.Y.Z`); no commitea ni taguea.
- `.github/workflows/release.yml` corre solo al hacer push de un tag `v*` y publica los APK por ABI + universal y `SHA256SUMS.txt` (la app verifica ese hash). Antes de compilar valida que el tag coincida con `versionName` y `versionCode`; después valida el APK real con `aapt2`. Un tag debe ser `vX.Y` (sin parche).
- Acciones CI están fijadas por SHA; no cambiar a tags flotantes. `softprops/action-gh-release` usa `overwrite_files`.
- Firma local: `keystore.properties` (gitignored). CI: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, `KEYSTORE_PATH`.
- No incluir secretos ni los Excel fuente de la raíz en commits. No hacer commit, tag o push salvo petición explícita.
- **Release pedido por el usuario:** antes de versionar, revisar `git status` y el diff completo e incluir **todos los cambios de código solicitados en la sesión**, no solo los del último módulo tocado. Excluir únicamente artefactos (`build/`, APKs, logs, `apk.txt`, `.claude/`). No dejar cambios de código pedidos sin commitear ni asumir que ya viajaron en una release anterior.
- **JAVA_HOME**: el JDK está en `~/.gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.7+6/Contents/Home` (no en `/Applications/Android Studio.app/...`). Anticipar `JAVA_HOME="..."` al ejecutar gradle.
