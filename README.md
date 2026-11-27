# tc

Een file manager met twee panelen voor de Mac, volledig met het toetsenbord te bedienen,
naar het voorbeeld van Total Commander. Geschreven in Java 21 met JavaFX.

- Alle toetsen: [SHORTCUTS.md](SHORTCUTS.md)
- Opzet en keuzes: [BOUWPLAN.md](BOUWPLAN.md)

## Installeren

```bash
./install.sh
```

Dit draait de tests, bouwt `tc.app` (met eigen Java-runtime), zet hem in `/Applications`
en maakt het commando `tc` in `~/.local/bin`. Daarna:

```bash
tc
```

Met een map erachter opent het actieve paneel daar, bijvoorbeeld `tc ~/git`.

## Starten zonder te installeren

Als je geen `.app` mag of wilt installeren, start je tc met gewone java:

```bash
./run.sh
```

Dat bouwt de jars als dat nodig is (Java 21 of nieuwer en Maven) en start daarna
`java -cp "target/app/*" com.vdzon.tc.Launcher`. Een map erachter werkt ook: `./run.sh ~/git`.
Bouw op de machine waar je hem draait: Maven haalt de JavaFX-onderdelen voor dat platform op,
dus de map `target/app` van een Apple Silicon-Mac werkt niet op een Intel-Mac of op Windows.

tc is voor macOS gemaakt. Prullenbak, openen met de standaard-app, Terminal en Quick Look
gebruiken macOS-commando's en werken niet op Windows of Linux.

## Eenmalig instellen op de Mac

1. **Functietoetsen.** Systeeminstellingen → Toetsenbord → "Gebruik F1, F2 enz. als
   standaardfunctietoetsen". Anders moet je bij elke F-toets `fn` indrukken.
2. **VoiceOver-toets uit.** Systeeminstellingen → Toetsenbord → Toetscombinaties →
   Toegankelijkheid → "VoiceOver in- of uitschakelen". macOS vangt `⌘F5` anders af voordat
   tc hem ziet. Tot die tijd werkt `⌘P` voor inpakken.
3. **Volledige schijftoegang.** Systeeminstellingen → Privacy en beveiliging → Volledige
   schijftoegang → tc toevoegen. Zonder dit vraagt macOS per map (Bureaublad, Documenten,
   Downloads) om toestemming. Na een nieuwe `./install.sh` kan macOS dit opnieuw vragen.

## Instellingen

In `~/Library/Application Support/tc/`:

- `keys.json`: de toetsen per actie. Pas een regel aan en start tc opnieuw. Acties die je
  weghaalt uit het bestand krijgen hun standaardtoetsen terug.
- `state.json`: open tabs, favorieten, venstergrootte, en `editor`: het commando voor `F4`
  (leeg = de standaard-app van macOS, of bijvoorbeeld `code` of `idea`).

## Ontwikkelen

```bash
mvn test
```

```bash
./build-app.sh
```

Het tweede commando bouwt `target/dist/tc.app` zonder te installeren. Met
`./make-testdata.sh /pad/naar/testmap` maak je een oefenmap met bestanden, mappen, een zip
en een groot bestand.

Opbouw van de code in `src/main/java/com/vdzon/tc`:

| Package | Inhoud |
|---|---|
| `fs` | Mappen inlezen, kopiëren, verplaatsen, verwijderen, zip, zoeken. Zonder UI, met unit-tests. |
| `keys` | Alle acties met hun standaardtoetsen, en het inlezen van `keys.json`. |
| `config` | Wat tussen twee sessies bewaard blijft. |
| `ui` | Hoofdvenster, bestandspaneel, dialogen, viewer, zoekvenster. |

## FTP

`⌃N` opent een nieuwe verbinding, `⌃F` toont de bewaarde servers en `⌃⇧F` verbreekt de
verbinding. Een server gedraagt zich daarna als een gewone map: `F3` bekijken, `F5`/`F6`
kopiëren en verplaatsen in beide richtingen, `F7` nieuwe map, `F8` verwijderen, `⇧F6`
hernoemen. In de padbalk en in het kopieervenster staat een server als
`ftp://gebruiker@server/pad`.

- Met het vinkje "Wachtwoord bewaren in de macOS-sleutelhanger" hoef je het wachtwoord maar
  één keer te typen. Het staat dan in je sleutelhanger (dienst `tc-ftp`, te zien in de app
  Sleutelhangertoegang) en nooit in `state.json`. Kies je een bewaarde server met `⌃F`, dan
  verbindt tc meteen. Haal je het vinkje weg, dan wordt het wachtwoord uit de sleutelhanger gewist.
- Het wachtwoord wordt pas bewaard nadat de verbinding gelukt is. Andere programma's die onder
  jouw account draaien kunnen het via het commando `security` opvragen; het is beschermd tegen
  anderen, niet tegen je eigen programma's.
- FTP en FTPS (expliciete TLS) worden ondersteund, SFTP niet. Gewone FTP stuurt je
  wachtwoord onversleuteld over het netwerk.
- FTPS is niet tegen een echte server getest; FTP wel tegen een testserver.
- `F4` (bewerken) werkt niet rechtstreeks op de server: kopieer het bestand eerst naar je Mac.
- Handmatig testen kan tegen de nepserver in `src/test/java/com/vdzon/tc/fs/TestFtpServer.java`
  (localhost, poort 2199).

## Slepen naar andere apps

Sleep een bestand of map met de muis uit een paneel naar Finder, Mail, een editor of een
andere app. Sleep je vanaf een gemarkeerde regel, dan gaan alle gemarkeerde bestanden mee.
De ontvangende app bepaalt wat er gebeurt: Finder verplaatst binnen dezelfde schijf en
kopieert naar een andere schijf; met `⌥` ingedrukt kopieert Finder altijd.

## Bekende beperkingen

- Slepen werkt alleen vanuit tc, niet naar tc toe, en niet vanuit een zip of vanaf een FTP-server.

- In een zip-bestand kun je bladeren, bekijken en eruit kopiëren, maar niet erin schrijven.
- Geen commandoregel, multi-rename of mappen vergelijken.
