# Bouwplan versie 1

Doel van v1: een file manager met twee panelen die je volledig met het toetsenbord
bedient, met alle regels uit [SHORTCUTS.md](SHORTCUTS.md) waar `v1` achter staat.
Zodra v1 af is, moet je Commander One kunnen wegdoen.

## Techniek

| Onderdeel | Keuze | Waarom |
|---|---|---|
| Taal | Java 21 | Staat al op deze Mac (naast 17) |
| Bouwtool | Maven | Je andere projecten gebruiken ook Maven; Gradle is niet geïnstalleerd |
| UI | JavaFX (OpenJFX via Maven), zonder FXML | UI in gewone Java-code is makkelijker te lezen en aan te passen |
| Bestanden | `java.nio.file` | Kopiëren, verplaatsen, symlinks, map-watching |
| Zip | Ingebouwde zip-filesystem van Java | Een zip gedraagt zich dan als een map; geen extra library |
| Prullenbak | `Desktop.moveToTrash()` | Zelfde prullenbak als Finder |
| Verpakken | `jpackage` | Maakt een gewone `tc.app` met eigen Java-runtime erin |
| Instellingen | JSON in `~/Library/Application Support/tc/` | Toetsen, favorieten, open tabs, vensterpositie |

Geen Spring en geen database; het blijft één kleine desktop-app.

## Opbouw van de code

| Package | Inhoud |
|---|---|
| `fs` | Map inlezen, kopiëren/verplaatsen/verwijderen met voortgang en annuleren, zip, zoeken. Kent geen UI, dus goed te testen. |
| `model` | Toestand van een paneel: tabs, huidige map, cursor, selectie, sortering, geschiedenis. |
| `keys` | Een enum met alle acties (`COPY`, `NEW_TAB`, `PACK` …) en een tabel toets → actie, geladen uit JSON. |
| `ui` | Hoofdvenster, bestandspaneel, dialogen, viewer. |
| `config` | Instellingen lezen en schrijven. |

Alle toetsen lopen via één tabel in `keys`. Daardoor kun je later een toets wijzigen in
een JSON-bestand zonder code aan te passen, en is `⌘` versus `⌥` nooit meer een
herbouwklus.

## Stappen

Elke stap levert iets op dat je kunt starten en gebruiken.

### 1. Skelet en toetsentest
- Maven-project, venster met twee panelen die een map tonen.
- Cursor met pijltjes, `↩` map in, `⌫` map uit, `Tab` wisselt van paneel.
- Een toetsentest: alle v1-combinaties indrukken en zien of ze bij de app aankomen.
  Hier blijkt welke systeemconflicten echt bestaan (`⌘F1`, `⌘F5`, `⌥`-pijltjes),
  vóórdat de rest erop gebouwd wordt.

### 2. Bestandsbewerkingen
- `F5` kopiëren, `F6` verplaatsen, `F7` nieuwe map, `F8` prullenbak, `⇧F8` definitief.
- `⇧F4` nieuw bestand, `⇧F5` kopie in dezelfde map, `⇧F6` hernoemen.
- Selecteren: `Spatie`, `⇧↓`, `⌃+`, `⌃-`, `⌃8`, `⌘A`.
- Voortgangsvenster met annuleren; vragen bij overschrijven.
- Klembord `⌘C` `⌘X` `⌘V`, uitwisselbaar met Finder.

### 3. Navigatie en tabs
- Tabs: `⌘T`, `⌘W`, `⌃Tab`, `⌥↑`, `⌥⇧↑`.
- Ander paneel: `⌥←` `⌥→`, panelen wisselen `⌃U`.
- Geschiedenis `⌘←` `⌘→` `⌘↓`, schijfkeuze `⌘F1` `⌘F2`, favorieten `⌃D`.
- Sorteren `⌥F3` t/m `⌥F6`, verborgen bestanden `⌘⇧.`, snelzoeken door te typen.
- Panelen verversen zichzelf als er op schijf iets verandert.

### 4. Bekijken, bewerken, zip, zoeken
- `F3` interne viewer (tekst, afbeeldingen, hex voor de rest).
- `F4` opent het bestand in een instelbare editor.
- `⌘F5` zippen, `⌘F9` unzippen, `↩` op een zip opent hem als map.
- `⌘F7` zoeken op naam en op inhoud, resultaat naar het paneel.
- `⌃⌥T` Terminal in de huidige map.

### 5. Echte app
- `jpackage` maakt `tc.app`; die zet je in Programma's.
- Bij afsluiten onthouden: tabs, mappen, sortering, venstergrootte.
- Eenmalig "Volledige schijftoegang" geven, zodat er geen root-folder-beperking is.

## Hoe ik controleer dat het werkt

- **Unit-tests** op `fs` en `model` met tijdelijke mappen: kopiëren, overschrijven,
  annuleren, zip in en uit, selectiepatronen, sortering.
- **De app zelf starten** na elke stap en de toetsen echt indrukken, met schermafbeelding
  als bewijs.
- Verwijderen en overschrijven test ik alleen in tijdelijke testmappen, nooit in je
  echte bestanden.

## Risico's

| Risico | Aanpak |
|---|---|
| macOS vangt een toets af vóór de app | Toetsentest in stap 1; alles is om te zetten via de JSON-tabel |
| `Tab` en pijltjes worden door JavaFX gebruikt voor focus | Centraal afvangen vóór JavaFX ze ziet; ook in stap 1 bewijzen |
| Trage UI bij grote mappen of lange kopieeracties | Bestandswerk altijd op een achtergrondthread; lijst is gevirtualiseerd |
| Privacy-meldingen van macOS (Bureaublad, Documenten, Downloads) | Tijdens ontwikkelen vraagt macOS dit aan de terminal/IDE; de `.app` krijgt Volledige schijftoegang |
| Fout in kopiëren of verplaatsen kost bestanden | Verplaatsen = kopiëren, controleren, dan pas bron weg; uitgebreide tests in stap 2 |

## Nog te kiezen

1. **Editor voor `F4`**: mijn voorstel is de standaard-app van macOS, instelbaar naar
   bijvoorbeeld VS Code of IntelliJ.
2. **Git**: mijn voorstel is `git init` in `tc/` en per stap committen, lokaal. Pushen
   naar GitHub pas als jij dat zegt.
3. **Naam van de app**: voorlopig `tc`.
