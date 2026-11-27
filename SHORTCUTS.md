# Total Commander-toetsen en de vertaling naar de Mac

Bron: de helppagina "Keyboard layout" van Total Commander, via een kopie op
softpanorama.org (2019). De officiële wikipagina op ghisler.ch bestaat niet meer.
In die kopie waren de plustekens bij de Num-toetsen weggevallen en stond F5/F6 door
elkaar; die heb ik uit mijn geheugen hersteld. Regels met een `*` stonden niet in de
bron en komen ook uit mijn geheugen.

De kolom **Wanneer** is mijn voorstel; pas hem gerust aan.
`v1` = zit erin. `v2` en `later` zijn niet gebouwd; Robbert heeft op 26 nov 2026 gezegd dat
die niet nodig zijn. `nee` = niet zinvol op de Mac.

## Basisregels voor de Mac

Symbolen: `⌃` Control, `⌥` Option, `⌘` Command, `⇧` Shift, `⌫` Backspace, `↩` Enter.

1. **F-toetsen blijven F-toetsen.** Zet in Systeeminstellingen → Toetsenbord
   "Gebruik F1, F2 enz. als standaardfunctietoetsen" aan, anders moet je steeds `fn`
   erbij indrukken. Een app kan dit niet zelf overnemen.
2. **Alt wordt `⌘`.** Command zit op de plek waar op een pc-toetsenbord Alt zit, naast
   de spatiebalk. Dus Alt+F1 is `⌘F1` en Alt+F5 is `⌘F5`.
3. **Ctrl+letter blijft de echte `⌃`.** Control+letter is op de Mac buiten tekstvelden
   vrijwel ongebruikt, dus `⌃T`, `⌃D`, `⌃Q`, `⌃M` werken precies zoals in Total Commander.
   Daarnaast krijgen de gewone Mac-toetsen een alias: `⌘C` `⌘X` `⌘V` `⌘A` `⌘T` `⌘W` `⌘R`.
4. **Ctrl+pijltjes en Ctrl+F-toetsen worden `⌥`.** macOS gebruikt `⌃←` `⌃→` `⌃↑` zelf
   voor Spaces en Mission Control, en `⌃F2` t/m `⌃F8` voor toetsenbordnavigatie.
5. **Afsluiten is `⌘Q`**, minimaliseren `⌘M`, zoals elke Mac-app.
6. **Ontbrekende toetsen.** Een MacBook heeft geen Insert, geen numeriek blok en geen
   PgUp/PgDn (wel `fn↑` / `fn↓`). Daarvoor staan hieronder vervangers.
7. **`⌫` is Backspace**, niet Delete. In Total Commander gaat Backspace een map omhoog;
   dat houden we zo. Verwijderen gaat met `F8` of `⌘⌫` (zoals in Finder).

### Eenmalig instellen

- **VoiceOver-toets uitzetten.** `⌘F5` zet standaard VoiceOver aan/uit en wordt hier
  inpakken. Zet hem uit in Systeeminstellingen → Toetsenbord → Toetscombinaties →
  Toegankelijkheid, anders gaat de Mac praten zodra je wilt zippen.

Getest op deze Mac (macOS 26): `⌘F5` wordt echt door macOS afgevangen en komt pas bij tc
aan als de VoiceOver-toets uit staat. `⌘F1`, `⌘F2`, `⌘F7`, `⌘F9`, de `⌥`-pijltjes,
`⌥F3` t/m `⌥F6` en `⌃Tab` komen zonder aanpassing aan.

## Functietoetsen

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| F1 | Help | `F1` | later |
| F2 | Bronpaneel opnieuw inlezen | `F2` | v1 |
| F3 | Bestand bekijken | `F3` (interne viewer), `⌘Y` voor Quick Look | v1 |
| F4 | Bestand bewerken | `F4` (instelbare editor) | v1 |
| F5 | Kopiëren naar het andere paneel | `F5` | v1 |
| F6 | Verplaatsen of hernoemen | `F6` | v1 |
| F7 | Nieuwe map | `F7` | v1 |
| F8 / Delete | Verwijderen naar prullenbak | `F8`, `⌘⌫` | v1 |
| Shift+F8 / Shift+Delete | Definitief verwijderen | `⇧F8`, `⌥⌘⌫` | v1 |
| F9 | Menu boven het bronpaneel | — (macOS-menubalk) | nee |
| F10 | Menu activeren | — (macOS-menubalk) | nee |

## Alt + functietoets

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Alt+F1 | Schijf kiezen, links | `⌘F1`: lijst met volumes, thuismap, favorieten | v1 |
| Alt+F2 | Schijf kiezen, rechts | `⌘F2` | v1 |
| Alt+F3 | Alternatieve viewer | `⌘F3`: openen met standaard-app | v2 |
| Alt+Shift+F3 | Interne viewer zonder plugins | `⌘⇧F3` | later |
| Alt+F4 | Afsluiten | `⌘Q` | v1 |
| Alt+F5 | Inpakken (zip) | `⌘F5`, of `⌘P` zolang de VoiceOver-toets aan staat | v1 |
| Alt+Shift+F5 | Verplaatsen naar archief | `⌘⇧F5` | v2 |
| Alt+F6 / Alt+F9 | Uitpakken | `⌘F9` en `⌘F6` | v1 |
| Alt+Shift+F9 | Archief testen | `⌘⇧F9` | later |
| Alt+F7 | Zoeken | `⌘F7`, `⌘F` | v1 |
| Alt+F8 | Geschiedenis van de commandoregel | `⌘F8` | v2 |
| Alt+F10 | Dialoog met mappenboom | `⌘F10` | later |
| Alt+F11 / Alt+F12 | Padbalk links / rechts openen | `⌘F11` / `⌘F12` | v2 |
| Alt+Shift+F11 | Focus naar de knoppenbalk | — | nee |

## Shift + functietoets

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Shift+F1 | Menu eigen kolommen | `⇧F1` | later |
| Shift+F2 | Mappen vergelijken | — (`⇧F2` is in tc hernoemen) | nee |
| Shift+F3 | Alleen bestand onder de cursor bekijken | `⇧F3` | v2 |
| Shift+F4 | Nieuw tekstbestand maken en openen | `⇧F4` | v1 |
| Shift+F5 | Kopiëren binnen dezelfde map | `⇧F5` | v1 |
| Shift+Ctrl+F5 | Snelkoppeling maken | `⇧⌥F5`: symlink | later |
| Shift+F6 | Inline hernoemen | `⇧F6` en `⇧F2` | v1 |
| Shift+F10 | Contextmenu | `⇧F10`, rechtsklik | v2 |
| Shift+Esc | Minimaliseren | `⌘M` | v1 |

## Navigatie

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Tab | Wisselen tussen links en rechts | `Tab` | v1 |
| Shift+Tab | Wisselen tussen lijst en aparte boom | `⇧Tab` | later |
| Enter | Map openen / bestand starten / commandoregel uitvoeren | `↩` | v1 |
| Backspace / Ctrl+PgUp | Map omhoog | `⌫`, `⌥fn↑` | v1 |
| Ctrl+PgDn | Map of archief openen | `⌥fn↓`, `↩` | v1 |
| Ctrl+\ (of Ctrl+<) | Naar de root | `⌃\` naar `/`; extra `⌘⇧H` naar thuismap | v1 |
| Alt+Left / Alt+Right | Vorige / volgende bezochte map | `⌘←` / `⌘→`, ook `⌘[` / `⌘]` | v1 |
| Alt+Down | Lijst met bezochte mappen | `⌘↓` | v1 |
| Ctrl+Left / Ctrl+Right | Map onder de cursor openen in het andere paneel | `⌥←` / `⌥→` | v1 |
| Ctrl+D | Favoriete mappen (hotlist) | `⌃D` | v1 |
| Ctrl+I | Naar het doelpaneel springen | `⌃I` | v2 |
| Ctrl+U | Panelen omwisselen | `⌃U` | v1 |
| Ctrl+Shift+U | Panelen en tabs omwisselen | `⌃⇧U` | v2 |
| Ctrl+R | Opnieuw inlezen | `⌃R`, `⌘R` | v1 |
| Alt+Enter | Eigenschappen | `⌘↩`, `⌘I` | v2 |
| Shift+Enter | Uitvoeren en venster open houden | — | nee |

## Tabs

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Ctrl+T | Nieuwe tab met dezelfde map | `⌃T`, `⌘T` | v1 |
| Ctrl+Shift+T | Nieuwe tab op de achtergrond | `⌃⇧T` | v2 |
| Ctrl+W | Tab sluiten | `⌃W`, `⌘W` | v1 |
| Ctrl+Shift+W | Alle tabs sluiten | `⌃⇧W` | v2 |
| Ctrl+Tab / Ctrl+Shift+Tab | Volgende / vorige tab | `⌃Tab` / `⌃⇧Tab` | v1 |
| Ctrl+Up | Map onder de cursor in nieuwe tab | `⌥↑` | v1 |
| Ctrl+Shift+Up | Idem, in het andere paneel | `⌥⇧↑` | v1 |

## Selecteren

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Insert | Selecteren en cursor omlaag | `⇧↓` (en `⇧↑` omhoog) | v1 |
| Spatie | Selecteren; bij een map ook grootte berekenen | `Spatie` | v1 |
| Num + | Selectie uitbreiden op patroon | `⌃+` (op het gewone toetsenbord: `⌃=`) | v1 |
| Num − | Selectie inkrimpen op patroon | `⌃-` | v1 |
| Num * | Selectie omkeren | `⌃8` (de `*`-toets) | v1 |
| Num / | Vorige selectie herstellen | `⌃/` | v2 |
| Shift+Num + / − / * | Idem, maar met mappen erbij (of juist zonder) | — | later |
| Ctrl+Num + / Ctrl+A | Alles selecteren | `⌃A`, `⌘A` | v1 |
| Ctrl+Num − | Niets selecteren | `⌃⇧A`, `⌘⇧A` | v1 |
| Alt+Num + | Alles met dezelfde extensie selecteren | `⌘+` (op het gewone toetsenbord: `⌘=`) | v2 |
| Alt+Num − | Dezelfde extensie deselecteren | `⌘-` | v2 |
| Ctrl+L | Ruimte van de selectie berekenen | `⌃L` | v2 |
| Alt+Shift+Enter | Grootte van alle mappen berekenen | `⌘⇧↩` | v2 |

Op een toetsenbord mét numeriek blok werken Num +, Num − en Num * daarnaast gewoon.

## Klembord

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Ctrl+C | Bestanden kopiëren naar klembord | `⌘C` | v1 |
| Ctrl+X | Bestanden knippen | `⌘X` | v1 |
| Ctrl+V | Plakken in de huidige map | `⌘V` | v1 |

Als dit via het systeemklembord loopt, kun je ook van en naar Finder kopiëren.

## Weergave en sorteren

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Ctrl+F1 | Korte weergave (alleen namen) | `⌥F1` | v2 |
| Ctrl+Shift+F1 | Miniaturen | `⌥⇧F1` | later |
| Ctrl+F2 | Volledige weergave | `⌥F2` | v2 |
| Ctrl+Shift+F2 | Weergave met commentaar | — | nee |
| Ctrl+F3 | Sorteren op naam | `⌥F3` | v1 |
| Ctrl+F4 | Sorteren op extensie | `⌥F4` | v1 |
| Ctrl+F5 | Sorteren op datum | `⌥F5` | v1 |
| Ctrl+F6 | Sorteren op grootte | `⌥F6` | v1 |
| Ctrl+F7 | Ongesorteerd | `⌥F7` | later |
| Ctrl+F8 | Mappenboom tonen | `⌥F8` | later |
| Ctrl+Shift+F8 | Boom: één, twee of uit | — | later |
| Ctrl+F10 | Alle bestanden tonen | `⌥F10` | v2 |
| Ctrl+F11 | Alleen programma's | — | nee |
| Ctrl+F12 | Eigen filter | `⌥F12` | v2 |
| Ctrl+B | Alle bestanden uit submappen plat tonen | `⌃B` | v2 |
| Ctrl+Shift+B | Idem voor geselecteerde mappen | `⌃⇧B` | later |
| Ctrl+Q | Quick view in het andere paneel | `⌃Q` | v2 |
| Ctrl+S | Snelfilter | `⌃S` | v2 |
| Ctrl+Shift+S | Laatste snelfilter opnieuw | `⌃⇧S` | later |
| Ctrl+H `*` | Verborgen bestanden aan/uit (niet standaard in TC) | `⌘⇧.` zoals in Finder | v1 |

## Zoeken in de lijst en commandoregel

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Ctrl+Alt+letters | Snel zoeken op naam | Gewoon letters typen | v1 |
| Letters typen | Naar de commandoregel | `⌃↓` zet de focus op de commandoregel | v2 |
| Ctrl+P | Huidig pad naar de commandoregel | `⌃P` | v2 |
| Ctrl+Enter `*` | Bestandsnaam naar de commandoregel | `⌃↩` | v2 |
| Ctrl+Shift+Enter `*` | Bestandsnaam met pad naar de commandoregel | `⌃⇧↩` | v2 |
| Ctrl+E `*` | Vorige commando terughalen | `⌃E` | v2 |

Total Commander stuurt letters standaard naar de commandoregel en zoekt met
Ctrl+Alt+letters. Hier is dat omgedraaid: letters typen zoekt direct in de lijst, en de
commandoregel bereik je met `⌃↓` (er is ook "Terminal hier openen").

## Overig

| Total Commander | Functie | Mac | Wanneer |
|---|---|---|---|
| Ctrl+M | Multi-rename tool | `⌃M` | v2 |
| Ctrl+Z | Commentaar bij bestand | — | nee |
| Ctrl+F9 | Bestand afdrukken | — | nee |
| Ctrl+F | Verbinden met FTP-server (bewaarde servers) | `⌃F` | v1 |
| Ctrl+Shift+F | FTP-verbinding verbreken | `⌃⇧F` | v1 |
| Ctrl+N | Nieuwe FTP-verbinding | `⌃N` | v1 |
| Ctrl+Shift+M | FTP-overdrachtsmodus | — | nee |

## Extra's die alleen op de Mac bestaan

| Functie | Mac | Wanneer |
|---|---|---|
| Sorteren door op een kolomtitel te klikken | muis | v1 |
| Knoppenbalk toont wat F1–F9 doen terwijl je `⌘`, `⌥` of `⇧` vasthoudt | — | v1 |
| Quick Look | `⌘Y` | v2 |
| Terminal openen in de huidige map | `⌃⌥T` | v1 |
| Tonen in Finder | `⌘⇧R` | v2 |
| Volume uitwerpen | `⌘E` | v2 |
| Zip-bestand openen als map | `↩` op het bestand | v1 |
