#!/bin/sh
# Maakt een testmap om tc in uit te proberen. Gebruik: ./make-testdata.sh /pad/naar/testmap
set -e
[ -n "$1" ] || { echo "Gebruik: $0 <map>" >&2; exit 1; }
here=$(cd "$(dirname "$0")" && pwd)
root=$1
rm -rf "$root"
mkdir -p "$root/links/documenten/2024" "$root/links/documenten/2025" "$root/links/foto's" \
         "$root/links/project/src/main" "$root/links/lege map" "$root/links/veel" "$root/rechts/doel"
cd "$root/links"

printf 'Boodschappen:\n- melk\n- brood\n- kaas\n' > documenten/boodschappen.txt
printf 'Notulen van de vergadering.\nActiepunt: tc testen.\n' > documenten/2024/notulen.txt
printf 'Jaaroverzicht 2025\n' > documenten/2025/overzicht.txt
printf '# Leesmij\n\nDit is een testbestand met een langere tekst.\n' > leesmij.md
printf 'naam;bedrag\nhuur;900\nstroom;85\n' > "kosten 2025.csv"
printf 'public class Main {\n    public static void main(String[] args) {\n        System.out.println("hallo");\n    }\n}\n' > project/src/main/Main.java
printf '<project/>\n' > project/pom.xml
printf 'geheim\n' > .verborgen
printf 'één\n' > "café menu.txt"
printf 'x\n' > Zebra.txt
printf 'x\n' > appel.txt
head -c 3000 /dev/urandom > binair.bin
ln -s leesmij.md "link naar leesmij.md"

# plaatjes
java "$here/packaging/MakeIcon.java" "foto's/panelen.png"
sips -s format jpeg -z 400 400 "foto's/panelen.png" --out "foto's/klein.jpg" >/dev/null

# veel bestanden om scrollen en snelzoeken te testen
i=1
while [ $i -le 300 ]; do
    printf 'bestand %s\n' "$i" > "veel/$(printf 'bestand-%03d.txt' $i)"
    i=$((i + 1))
done
for n in alfa bravo charlie delta echo foxtrot; do printf '%s\n' "$n" > "veel/$n.log"; done

# een bestaand zip-bestand, en een groot bestand voor het voortgangsvenster
(cd documenten && zip -qr ../archief.zip .)
mkfile -n 300m groot.dat 2>/dev/null || dd if=/dev/zero of=groot.dat bs=1m count=300 2>/dev/null

# aan de rechterkant alvast een bestand dat botst bij kopiëren
printf 'oude versie\n' > "$root/rechts/leesmij.md"
echo "Testmap gemaakt: $root"
