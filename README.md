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

## Bekende beperkingen van versie 1

- In een zip-bestand kun je bladeren, bekijken en eruit kopiëren, maar niet erin schrijven.
- Geen commandoregel, multi-rename, mappen vergelijken of FTP; die staan als `v2` of
  `later` in SHORTCUTS.md.
