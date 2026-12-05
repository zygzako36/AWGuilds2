# AW Guilds

Autorski plugin gildii + serc gildii + wojen na serwer Minecraft 1.21.4 (Spigot API, działa na Spigot i Paper).
Jeden plik `.jar`, dane w SQLite (`plugins/AWGuilds/awguilds.db`), wszystko konfigurowalne w `config.yml`.

## Budowanie

**Wariant A – GitHub (bez instalowania czegokolwiek):**
1. Utwórz repozytorium na GitHubie i wrzuć do niego zawartość tego folderu.
2. Zakładka *Actions* → workflow *Build* → po zakończeniu pobierz artefakt `AWGuilds` (plik `AWGuilds.jar`).

**Wariant B – lokalnie:** JDK 21 + Maven, następnie `mvn package` → `target/AWGuilds.jar`.

Wrzuć `AWGuilds.jar` do `plugins/` na Craftserve i zrestartuj serwer.

## Co jest zaimplementowane
- Gildie: `/g zaloz` (3 osoby obok siebie + koszt), zaproszenia, rangi (Szef/Wiceszef/Członek), sloty 3→10, teren 15×15→95×95.
- Serce = End Crystal z HP nad głową, 1000 HP, regeneracja 1 HP/5 min (poza wojną), leczenie złocistym melonem (+5 HP).
- Claimy: budowanie, niszczenie, skrzynie/drzwi/redstone, płyny, tłoki, ogień, wybuchy, ramki/armor standy, zwierzęta.
- Wojny: wypowiedzenie z 15 h wyprzedzeniem, start 16:00–00:00, 60 min, kolejkowanie, 15 min ochrony po wojnie,
  zniszczenie serca = rozwiązanie gildii, upływ czasu = remis. Wojny przetrwają restart.
- Spawn: bez PvP, bez obrażeń, bez budowania. Granica świata 5000×5000.
- `/spawn /home /sethome /tpa /tpaccept /tpdeny`, tag gildii w czacie.
- Admin: `/awg reload`, `/awg bypass` (uprawnienie `awguilds.admin`).

## Przyjęte ustalenia (do zmiany w config.yml)
Koszt wojny: 16 diamentów · armaty: zwykłe TNT/redstone (plugin pilnuje tylko, czy wybuch jest dozwolony) ·
serce przenoszone przez szefa (24 h cooldown + koszt) · brak PvP w gildii · border 5000.
Obrażenia serca: ręka/miecz/strzała 5 HP, TNT 40 HP.
Gildia poniżej 3 członków nie może wypowiadać wojen.

## Znane uproszczenia
- Wybuch TNT odpalonego redstonem (bez gracza-źródła) zrani serce, jeśli gildia jest w wojnie – plugin nie zna wtedy właściciela armaty.
- Współzałożyciele są dodawani automatycznie (muszą stać obok i być online), bez osobnego potwierdzania.
