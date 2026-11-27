# ☁ Night Launcher

Minecraft launcher completo, scritto in **Java 17 + JavaFX**, build **Gradle**. Interfaccia moderna, minimal e **dark mode**.

## Funzionalità

- ✅ **Login Microsoft** (device code flow: apri la pagina, inserisci il codice, fatti) + **account offline**
- ✅ **Versioni ufficiali**: tutte le release e snapshot Mojang (download automatico di librerie, jar client, asset, natives con verifica SHA-1)
- ✅ **Fabric / Quilt**: installazione nativa via meta API (`meta.fabricmc.net` / `meta.quiltmc.org`)
- ✅ **Forge / NeoForge**: download ed esecuzione dell'installer ufficiale (`--installClient`)
- ✅ **Gestione profili e istanze**: ogni istanza ha nome, versione, loader e `.minecraft` propria
- ✅ **Download automatico di mod, resource pack e shader** da [Modrinth](https://modrinth.com), con filtro per loader e versione di Minecraft, più gestione di quelli installati
- ✅ **Skin changer**: upload di una PNG (classic/slim) direttamente sull'account Microsoft
- ✅ **Boost FPS**: preset JVM G1GC (stile Lunar/AIKAR) attivabile da Impostazioni + raccomandazioni Sodium/Lithium installabili con un click
- ✅ **HUD mod inclusa** (`extras/hud-mod`): mod Fabric con FPS, coordinate, bioma, RAM e ping in overlay, stile Lunar
- ✅ Console di gioco integrata con log in tempo reale
- ✅ **Installer Windows** (.msi/.exe con JRE inclusa e scorciatoie) generabile con un comando — oppure scaricabile già pronto da GitHub Actions

## Requisiti

- **JDK 17+** (per compilare; per giocare ai Minecraft moderni serve Java 17/21 — il launcher li cerca da solo sul sistema, altrimenti impostali in *Impostazioni*)
- Un **Client ID Microsoft Azure** per il login online (vedi sotto). Senza Client ID funziona solo la modalità offline.

## Setup Client ID Microsoft (una volta sola)

1. Vai su [portal.azure.com](https://portal.azure.com) → **Microsoft Entra ID** → **App registrations** → **New registration**
2. Nome: `Night Launcher`; *Supported account types*: **Personal Microsoft accounts only**
3. Piattaforma: **Mobile and desktop applications** → callback `http://localhost`
4. Abilita *Allow public client flows* → **Yes**
5. Copia l'**Application (client) ID** e incollalo in **Impostazioni → Microsoft Client ID** nel launcher

## Come si apre in IntelliJ IDEA

1. **File → Open** → seleziona la cartella `night-launcher` (Gradle lo riconosce da solo e sincronizza)
2. Attendi l'import di Gradle (JDK 17)
3. Esegui la task `run` (pannello Gradle → Tasks → application → **run**) oppure il main `com.night.launcher.Bootstrap`

### Build del jar distribuibile

```bash
gradle shadowJar           # oppure ./gradlew shadowJar se usi il wrapper
# → build/libs/night-launcher-1.0.0-all.jar
java -jar build/libs/night-launcher-1.0.0-all.jar
```

> Nota: nel pacchetto non c'è il wrapper pre-generato; IntelliJ usa il suo Gradle automaticamente.
> Da terminale: installa Gradle 8+ ed esegui `gradle wrapper` una volta per generare `./gradlew`.

### Run da terminale

```bash
gradle run
```

### Installer Windows (.msi / .exe) — doppio click e si installa 🔥

Il progetto genera un **installer nativo con JRE inclusa**: chi lo installa non ha bisogno di Java né di nulla altro. Con scorciatoie automatiche nel menu Start e sul desktop.

Requisiti *sul PC dove compili* (una volta sola):

1. **JDK 17+** (es. [Temurin](https://adoptium.net)) e **Gradle 8+**
2. **[WiX Toolset 3.x](https://wixtoolset.org/)** (solo per .msi/.exe; lo aggiungi al PATH durante l'installazione)

Poi:

```bash
gradle jpackage
# → build/jpackage/NightLauncher-1.0.0.msi
# (equivalente a: gradle jpackage -PinstallerType=msi)
```

Doppio click sul .msi → Night Launcher installato e avviabile sempre, come un programma qualsiasi.

Alternative:

```bash
gradle jpackage -PinstallerType=exe         # installer .exe (richiede WiX)
gradle jpackage -PinstallerType=app-image   # cartella portabile con NightLauncher.exe (nessun WiX)
```

> Su macOS/Linux lo stesso comando genera .dmg/.pkg e .deb/.rpm con icona e JRE inclusa.

### Build della HUD mod

```bash
cd extras/hud-mod
gradle build               # → build/libs/night-hud-1.0.0.jar
```

Copia il jar risultante nella cartella `mods` dell'istanza (o installalo dalla sezione **Mod** del launcher). Richiede **Fabric API**. Config: `.minecraft/config/nighthud.json`.

## Struttura del progetto

```
night-launcher/
├── build.gradle / settings.gradle        Gradle (JavaFX 21 + Gson, fat jar con Shadow)
├── src/main/java/com/night/launcher/
│   ├── Bootstrap.java / LauncherApp.java   Avvio applicazione
│   ├── LauncherContext.java                Config, stato condiviso, flusso "Gioca"
│   ├── auth/                               Account, store, Microsoft Auth (device code → XBL → XSTS → MC)
│   ├── core/                               Manifest Mojang, parsing version JSON, downloader parallelo, runner
│   ├── loader/                             Fabric/Quilt (meta API) e Forge/NeoForge (installer)
│   ├── instance/                           Profili/istanze
│   ├── mods/                               Modrinth API (search + download)
│   ├── skins/                              Upload skin Mojang
│   ├── perf/                               Preset JVM per FPS
│   ├── ui/                                 Schermate JavaFX + CSS dark
│   └── util/                               HTTP, JSON, OS
├── src/main/resources/css/dark.css         Tema dark
└── extras/hud-mod/                         Mod Fabric "Night HUD" (stile Lunar)
```

## Come funziona l'avvio (in breve)

1. Il launcher risolve il **JSON di versione** (vanilla dal manifest Mojang, Fabric/Quilt dalla meta API con merge delle librerie vanilla, Forge/NeoForge dall'installer)
2. Scarica in parallelo **librerie + jar client + asset + natives** (checksum SHA-1) in `~/.nightlauncher`
3. Costruisce la **riga di comando** (JVM args, classpath, natives, asset index, placeholder `${auth_player_name}` ecc.) e avvia il processo con Java ≥ 17/21 in base alla versione
4. L'output di gioco finisce nella console integrata e in `launcher-log.txt` nell'istanza

## Limiti noti / onesti

- **Cosmetici**: i cosmetici visibili agli altri giocatori (capi, ali ecc.) richiedono che anche gli altri utenti abbiano la stessa mod client: non c'è un modo "vanilla" per farlo. La skin, invece, è il modo supportato ed è inclusa.
- Le versioni **molto vecchie** (legacy assets pre-1.7) non sono testate a fondo: consigliate release 1.8+.
- Forge richiede qualche minuto in più la prima volta (esegue l'installer ufficiale).

## Licenza

Uso educativo. Minecraft © Mojang/Microsoft — questo progetto non è affiliato a Mojang né distribuisce asset protetti: scarica sempre i jar direttamente dai server ufficiali Mojang, come fa questo launcher.
