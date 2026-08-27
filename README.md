# Battleship — Client / Server (Java + JavaFX)

# Δημιουργοί

Δράκος Ηλίας
Ιωάννης Μάριος Δαμαλάς

Υλοποίηση του παιχνιδιού **Ναυμαχία (Battleship)** με αρχιτεκτονική Client–Server πάνω από TCP Sockets.
Ο Server κρατάει **ολόκληρη τη λογική του παιχνιδιού** (authoritative server) και οι Clients λειτουργούν ως
"λεπτά" interfaces που στέλνουν εντολές και ζωγραφίζουν ό,τι τους πει ο Server.

Το project υποστηρίζει **δύο διαφορετικούς clients** που μιλάνε το ίδιο ακριβώς πρωτόκολλο:

| Client | Αρχείο | Περιβάλλον |
|---|---|---|
| Γραφικός | `Client.java` | JavaFX (παράθυρα, grid από Buttons, dialogs) |
| Τερματικού | `TerminalClient.java` | Κονσόλα (ASCII grid, text commands) |

Ένας παίκτης σε GUI μπορεί να παίξει κανονικά εναντίον παίκτη σε τερματικό.

---

## Πίνακας Περιεχομένων

1. [Αρχιτεκτονική](#αρχιτεκτονική)
2. [Δομή Αρχείων](#δομή-αρχείων)
3. [Εγκατάσταση & Εκτέλεση](#εγκατάσταση--εκτέλεση)
4. [Ροή του Παιχνιδιού](#ροή-του-παιχνιδιού)
5. [Κανόνες Παιχνιδιού](#κανόνες-παιχνιδιού)
6. [Πρωτόκολλο Επικοινωνίας](#πρωτόκολλο-επικοινωνίας)
7. [Λογική ανά Κλάση](#λογική-ανά-κλάση)
8. [Πολυνηματισμός & Συγχρονισμός](#πολυνηματισμός--συγχρονισμός)
9. [Δομές Δεδομένων & Σχεδιαστικές Επιλογές](#δομές-δεδομένων--σχεδιαστικές-επιλογές)
10. [Διαχείριση Σφαλμάτων & Αποσυνδέσεων](#διαχείριση-σφαλμάτων--αποσυνδέσεων)
11. [Οδηγός Χρήσης TerminalClient](#οδηγός-χρήσης-terminalclient)

---

## Αρχιτεκτονική

```
                          ┌──────────────────────────┐
                          │         SERVER           │
                          │      (port 7777)         │
                          │                          │
                          │  • Game State            │
                          │  • Κανόνες / Validation   │
                          │  • Score / Turns         │
                          │  • PC Bot (AI)           │
                          └───────────┬──────────────┘
                                      │
                    ┌─────────────────┴─────────────────┐
                    │                                   │
          ┌─────────▼─────────┐               ┌─────────▼─────────┐
          │  ClientHandler #1 │               │  ClientHandler #2 │
          │     (Thread)      │               │     (Thread)      │
          └─────────┬─────────┘               └─────────┬─────────┘
                    │  TCP Socket                       │  TCP Socket
          ┌─────────▼─────────┐               ┌─────────▼─────────┐
          │   Client (JavaFX) │               │  TerminalClient   │
          │     PLAYER 1      │               │     PLAYER 2      │
          │      (HOST)       │               │     (GUEST)       │
          └───────────────────┘               └───────────────────┘
```

**Βασική αρχή σχεδίασης:** ο Client **δεν αποφασίζει ποτέ** αν μια βολή είναι έγκυρη, αν ένα πλοίο
βυθίστηκε ή ποιανού είναι η σειρά. Απλώς στέλνει `FIRE A5` και περιμένει την απόφαση του Server.
Έτσι αποφεύγεται κάθε πιθανότητα cheating ή αποσυγχρονισμού μεταξύ των δύο παικτών.

---

## Δομή Αρχείων

```
src/main/java/gr/uop/
│
├── Server.java          # Ο κεντρικός server: lobby, ρυθμίσεις, σειρές, σκορ, bot, τέλος παιχνιδιού
├── ClientHandler.java   # Ένα thread ανά παίκτη: authentication, event loop, δρομολόγηση εντολών
│
├── ServerBoard.java     # Το ταμπλό ενός παίκτη (server-side): βολές, κανόνας απειλής, μετακινήσεις
├── ServerShip.java      # Μοντέλο πλοίου: συντεταγμένες, χτυπήματα, βύθιση, "pristine" έλεγχος
│
├── Client.java          # Γραφικός client (JavaFX) — 3 σκηνές: Setup / Placement / Battle
├── TerminalClient.java  # Client κονσόλας — state machine με text commands
└── UIHelper.java        # Κοινά UI components (MenuBar + Help, Game Over Leaderboard dialog)
```

### Γιατί χωριστά `ServerBoard` / `ServerShip`

Ο διαχωρισμός κρατάει το **μοντέλο** (τι είναι ένα πλοίο, τι κάνει ένα ταμπλό) εντελώς ανεξάρτητο
από το **δίκτυο** (`Server`, `ClientHandler`) και από την **παρουσίαση** (`Client`, `TerminalClient`).
Ο `Server` δεν ξέρει πώς αποθηκεύονται τα πλοία, το `ServerBoard` δεν ξέρει τι είναι socket.

---

## Εγκατάσταση & Εκτέλεση

### Απαιτήσεις
- **JDK 17+**
- **JavaFX SDK** (μόνο για τον γραφικό `Client` — ο `TerminalClient` τρέχει με σκέτη Java)
- Προαιρετικά **Maven**, αν το project έχει στηθεί με το JavaFX archetype

### Σειρά εκκίνησης

> Ο Server πρέπει **πάντα** να ξεκινάει πρώτος, αλλιώς οι clients θα πάρουν `Connection refused`.

**1. Εκκίνηση Server**
```bash
mvn compile
mvn exec:java -Dexec.mainClass="gr.uop.Server"
```

**2. Εκκίνηση Γραφικού Client** (σε νέο τερματικό)
```bash
mvn javafx:run
```

**3. Εκκίνηση Client Τερματικού** (σε νέο τερματικό)
```bash
mvn exec:java -Dexec.mainClass="gr.uop.TerminalClient"
```

### Χωρίς Maven

```bash
# Compile
javac -d out --module-path /path/to/javafx-sdk/lib \
      --add-modules javafx.controls src/main/java/gr/uop/*.java

# Server
java -cp out gr.uop.Server

# Terminal Client (δεν χρειάζεται JavaFX)
java -cp out gr.uop.TerminalClient

# GUI Client
java -cp out --module-path /path/to/javafx-sdk/lib \
     --add-modules javafx.controls gr.uop.Client
```

### Ρυθμίσεις Δικτύου

| Παράμετρος | Τιμή | Πού ορίζεται |
|---|---|---|
| Port | `7777` | `Server.PORT`, `Client.SERVER_PORT`, `TerminalClient.SERVER_PORT` |
| IP | `localhost` | `Client.SERVER_IP`, `TerminalClient.SERVER_IP` |
| Μέγιστοι παίκτες | `2` | `Server.MAX_PLAYERS` |

Για παιχνίδι σε τοπικό δίκτυο, αλλάζουμε το `SERVER_IP` στους clients με τη διεύθυνση IP
του μηχανήματος που τρέχει τον Server.

---

## Ροή του Παιχνιδιού

```
CONNECT ──► NAME ──► SETUP (μόνο ο Host) ──► PLACEMENT ──► BATTLE ──► GAME_OVER
                            │                                            │
                            └── UPDATE_SETTINGS ──► live preview          └──► Play Again / Exit
                                στον Guest
```

### 1. Σύνδεση & Ταυτοποίηση
Ο Server ζητάει όνομα (`REQUEST: Enter your name`). Μόλις το λάβει, καλείται η `assignRole()`:
ο **πρώτος** που συνδέεται γίνεται **Player 1 / HOST**, ο **δεύτερος** **Player 2 / GUEST**.

### 2. Φάση Ρυθμίσεων (Lobby)
Μόνο ο Host ρυθμίζει:

| Ρύθμιση | Επιτρεπτές τιμές | Έλεγχος |
|---|---|---|
| Γραμμές | 10–15 | Client-side **και** Server-side |
| Στήλες | 10–15 | Client-side **και** Server-side |
| Αντίπαλος | `Human` / `PC` | — |
| Λήξη | `Until_End` / αριθμός κινήσεων > 0 | Client-side |

Ο Guest βλέπει τα πεδία **απενεργοποιημένα** αλλά **ενημερώνονται σε πραγματικό χρόνο**:
κάθε αλλαγή του Host στέλνει `UPDATE_SETTINGS` μέσω listeners στα JavaFX properties, ο Server το
κάνει broadcast και ο Guest ενημερώνει το UI του χωρίς να μπορεί να το πειράξει.

> **Επιλογή `PC`:** αν ο Host επιλέξει υπολογιστή ενώ υπάρχει ήδη συνδεδεμένος Guest, ο Guest
> αποσυνδέεται με μήνυμα, και ο Server απορρίπτει κάθε νέα σύνδεση όσο είναι ενεργό το PC mode.

### 3. Φάση Τοποθέτησης
Και οι δύο παίκτες τοποθετούν **ταυτόχρονα** τα 7 πλοία τους. Κάθε επιτυχής τοποθέτηση στέλνει
`PLACE_SHIP` στον Server· όταν τελειώσουν όλα, στέλνεται `SHIPS_READY`.

- **GUI:** dropdown με τα πλοία που απομένουν, πληκτρολόγηση ή κλικ στο grid για τη συντεταγμένη,
  radio buttons για κατεύθυνση, ή κουμπί **Random Placement**.
- **Terminal:** ο client ζητάει τα πλοία **ένα-ένα με τη σειρά** (`A5 H`), ή `random` για αυτόματη
  τοποθέτηση όσων απομένουν.

### 4. Φάση Μάχης
Ο Server επιλέγει **τυχαία** ποιος ξεκινάει (`Math.random() < 0.5`) και στέλνει `TURN <id>`.
Στο GUI ενεργοποιείται/απενεργοποιείται ολόκληρο το `enemyGridPane` ανάλογα με τη σειρά, οπότε
είναι **αδύνατο** να πυροβολήσεις εκτός σειράς.

### 5. Τέλος & Leaderboard
Ο Server κάνει broadcast `REVEAL_BOARD` για κάθε παίκτη (αποκάλυψη των πλοίων που δεν βρέθηκαν)
και μετά `GAME_OVER`. Στο GUI εμφανίζεται dialog με `TableView` (Όνομα / Σκορ) και επιλογές
**Play Again** (αποσύνδεση + επιστροφή στο Setup) ή **Exit**.

---

## Κανόνες Παιχνιδιού

### Στόλος (7 πλοία ανά παίκτη)

| Πλοίο | Πλήθος | Μέγεθος | Γράμμα | Πόντοι | Μετακινείται σε απειλή; |
|---|---|---|---|---|---|
| Carrier | 2 | 5 | `A` | 5 | Ποτέ |
| Destroyer | 3 | 3 | `D` | 2 | 1 προσπάθεια |
| Submarine | 2 | 1 | `S` | 3 | Έως ότου βρει θέση |

### Βολές

| Αποτέλεσμα | Τι σημαίνει | Σειρά |
|---|---|---|
| `MISS` | Κενό νερό | Περνάει στον αντίπαλο |
| `HIT` | Χτύπημα σε πλοίο | **Παίζεις ξανά** |
| `SUNK` | Βυθίστηκε ολόκληρο το πλοίο | **Παίζεις ξανά** + πόντοι |
| `INVALID` | Εκτός ορίων ή ήδη χτυπημένο τετράγωνο | Ξαναπροσπαθείς |

### Κανόνας Απειλής (Threat Rule)

Ο πιο ιδιαίτερος κανόνας του παιχνιδιού, υλοποιημένος στη `ServerBoard.processThreats()`:

> Μετά από **κάθε** βολή, ελέγχονται τα **4 γειτονικά** τετράγωνα (πάνω, κάτω, αριστερά, δεξιά).
> Αν σε κάποιο από αυτά βρίσκεται πλοίο που **δεν έχει δεχθεί ούτε ένα χτύπημα** (`isPristine()`)
> και **δεν είναι Carrier**, τότε «τρομάζει» και **μετακινείται** σε νέα τυχαία θέση.

Λεπτομέρειες υλοποίησης:
- Το πλοίο αφαιρείται **προσωρινά** από το grid πριν αναζητηθεί νέα θέση, ώστε να μην συγκρούεται
  με τον εαυτό του.
- Η νέα θέση πρέπει να είναι εντός ορίων, **κενή**, και σε τετράγωνα που ο αντίπαλος **δεν έχει
  ξαναπυροβολήσει** (αλλιώς το πλοίο θα «κρυβόταν» σε ήδη γνωστό σημείο).
- **Destroyer:** μία μόνο προσπάθεια. Αν αποτύχει, μένει στη θέση του.
- **Submarine:** προσπαθεί συνεχώς μέχρι να βρει έγκυρη θέση.
- Αν η μετακίνηση αποτύχει, το πλοίο **επαναφέρεται ακριβώς στις παλιές του συντεταγμένες**
  (rollback) — δεν χάνεται ποτέ πλοίο από το grid.
- Ενημερώνεται **μόνο ο ιδιοκτήτης** του πλοίου με `SHIP_MOVED`, ποτέ ο αντίπαλος.

### Συνθήκες Λήξης

| Συνθήκη | Νικητής |
|---|---|
| `WON_BY_SINKING_ALL` | Όποιος βύθισε όλα τα εχθρικά πλοία |
| `WON_BY_MAX_MOVES` | Ο παίκτης με το **μεγαλύτερο σκορ** (`0` = ισοπαλία) |
| `DISCONNECT` | Ο παίκτης που έμεινε συνδεδεμένος |

Ο μετρητής `halfMovesPlayed` μετράει **μισές κινήσεις**: 2 μισές κινήσεις = 1 πλήρης γύρος
(`halfMovesPlayed / 2 >= maxMoves`).

---

## Πρωτόκολλο Επικοινωνίας

Πρωτόκολλο **κειμένου, γραμμή-προς-γραμμή**, πάνω από TCP. Επιλέχθηκε αντί για serialized objects
γιατί είναι αναγνώσιμο από άνθρωπο, εύκολα debuggable, και επιτρέπει σε **οποιονδήποτε** client
(GUI ή τερματικού) να μιλήσει με τον ίδιο Server.

### Client ➜ Server

| Εντολή | Μορφή | Ποιος τη στέλνει |
|---|---|---|
| Όνομα | `<name>` | Όλοι, μία φορά στην αρχή |
| Live ρυθμίσεις | `UPDATE_SETTINGS <rows> <cols> <opp> <end>` | Μόνο Host |
| Οριστικοποίηση | `<rows> <cols> <opp> <end>` | Μόνο Host |
| Τοποθέτηση | `PLACE_SHIP <type> <letter> <points> <c1> <c2>...` | Όλοι |
| Ολοκλήρωση | `SHIPS_READY` | Όλοι |
| Βολή | `FIRE <coord>` | Όποιος έχει σειρά |

### Server ➜ Client

| Μήνυμα | Μορφή | Σημασία |
|---|---|---|
| Αίτημα ονόματος | `[SERVER] REQUEST: Enter your name:` | Έναρξη handshake |
| Ρόλος Host | `[SERVER] HOST: Enter board dimensions` | Είσαι Player 1 |
| Ρόλος Guest | `[SERVER] GUEST: Waiting for Player 1` | Είσαι Player 2 |
| Live ρυθμίσεις | `[SERVER] UPDATE_SETTINGS <r> <c> <opp> <end>` | Preview στον Guest |
| Φάση τοποθέτησης | `[SERVER] PHASE: PLACEMENT <rows> <cols>` | Χτίσε το grid |
| Έναρξη μάχης | `[SERVER] PHASE: BATTLE_START <p1> <p2>` | Χτίσε τη σκηνή μάχης |
| Σειρά | `[SERVER] TURN <playerId>` | Ποιος παίζει |
| Δική μου βολή | `[SERVER] SHOT_RESULT <coord> <result> <points> [letter] [coords]` | Αποτέλεσμα βολής |
| Βολή αντιπάλου | `[SERVER] OPPONENT_SHOT <coord> <result> [letter] [coords]` | Με πυροβόλησαν |
| Μετακίνηση | `[SERVER] SHIP_MOVED TYPE:<type> <old> TO <new>` | Το πλοίο μου έφυγε |
| Αποκάλυψη | `[SERVER] REVEAL_BOARD <playerId> <C1:L,C2:L,...>` | Δείξε τα κρυμμένα πλοία |
| Τέλος | `[SERVER] GAME_OVER <winnerId> <reason> <p1>:<s1> <p2>:<s2>` | Leaderboard |
| Πληροφορία | `[SERVER] INFO: <text>` | Ενημερωτικό μήνυμα |
| Σφάλμα | `[SERVER] ERROR: <text>` / `REJECTED: <text>` | Λάθος input ή απόρριψη |

> **Σημείωση:** τα ονόματα παικτών στο `GAME_OVER` στέλνονται με `_` αντί για κενά
> (`replace(" ", "_")`) και ο client τα επαναφέρει, ώστε το `split(" ")` να μη σπάει σε
> ονόματα με κενά.

---

## Λογική ανά Κλάση

### `Server.java`
Ο «διαιτητής» του παιχνιδιού.
- **`startServer()`** — άπειρος βρόχος `accept()`. Απορρίπτει συνδέσεις αν το lobby είναι γεμάτο
  ή αν είναι ενεργό το PC mode, στέλνοντας `REJECTED` πριν κλείσει το socket.
- **`assignRole()`** — αναθέτει Host/Guest με βάση τη θέση στη λίστα `players`. Αν ο Host έχει ήδη
  δηλώσει διαστάσεις πριν έρθει ο Guest, στέλνει αμέσως `PHASE: PLACEMENT` και στους δύο.
- **`setGameDimensions()`** — αποθηκεύει τις ρυθμίσεις, μεταφράζει το `Until_End` σε `maxMoves = -1`.
- **`playerIsReady()`** — μετράει τους έτοιμους παίκτες. Το `expectedPlayers` είναι `1` σε PC mode
  και `players.size()` σε Human mode, οπότε η ίδια συνάρτηση καλύπτει και τις δύο περιπτώσεις.
- **`processShot()`** — η καρδιά της μάχης: έλεγχος σειράς ➜ αποτέλεσμα βολής ➜ σκορ ➜ ενημέρωση
  και των δύο παικτών ➜ κανόνας απειλής ➜ έλεγχος λήξης ➜ αλλαγή σειράς.
- **PC Bot** — `placePCShips()` (τυχαία τοποθέτηση ίδιου στόλου) και `triggerPCTurn()`.
- **`removePlayer()`** — καθαρισμός και ανάθεση νίκης σε αποσύνδεση (βλ. παρακάτω).

### `ClientHandler.java`
Ένα instance ανά συνδεδεμένο παίκτη, τρέχει σε **δικό του thread** (`implements Runnable`).
Χωρίς αυτό, ο Server θα «πάγωνε» περιμένοντας input από τον Player 1 και ο Player 2 δεν θα
μπορούσε ποτέ να συνδεθεί. Αναλαμβάνει:
1. Το handshake ονόματος.
2. Τον βρόχο ανάγνωσης εντολών και τη **δρομολόγησή** τους στις κατάλληλες μεθόδους του `Server`.
3. Τον έλεγχο δικαιωμάτων — π.χ. `UPDATE_SETTINGS` και ρυθμίσεις γίνονται δεκτές **μόνο** αν
   `playerId == 1`.
4. Το `finally` block που καλεί **πάντα** `server.removePlayer(this)`, ακόμα κι αν πεταχτεί
   exception ή ο client κλείσει βίαια το παράθυρο.

### `ServerBoard.java`
Το ταμπλό ενός παίκτη στη μεριά του Server.
- `grid` : `Map<String, ServerShip>` — αντιστοιχεί συντεταγμένη ➜ πλοίο. **Δεν** χρησιμοποιείται
  δισδιάστατος πίνακας: το `HashMap` δίνει **O(1)** αναζήτηση, δεν σπαταλά μνήμη για τα κενά
  τετράγωνα (τα περισσότερα σε ένα 15×15 ταμπλό), και δουλεύει άμεσα με το `"A5"` string format
  του πρωτοκόλλου.
- `previousShots` : `Map<String, ShotResult>` — αποτρέπει διπλές βολές στο ίδιο σημείο και
  χρησιμοποιείται και από τον κανόνα απειλής.
- `isWithinBounds()` — μετατρέπει `"A5"` ➜ `(row 0, col 5)` με αριθμητική ASCII (`rowChar - 'A'`)
  και επικυρώνει τα όρια.
- `areAllShipsSunk()` — έλεγχος νίκης με διάσχιση των τιμών του grid.
- `getBoardStateString()` — σειριοποιεί το ταμπλό σε `A1:A,A2:A,B5:D,...` για το `REVEAL_BOARD`.

### `ServerShip.java`
Μοντέλο πλοίου με δύο `Set<String>`: `occupiedCoords` (πού βρίσκεται) και `hitCoords` (πού
χτυπήθηκε).
- `isSunk()` ➜ `hitCoords.size() == occupiedCoords.size()`
- `isPristine()` ➜ `hitCoords.isEmpty()` — απαραίτητο για τον κανόνα απειλής.
- `clearCoordinates()` / `addCoordinate()` ➜ επιτρέπουν την ατομική μετακίνηση ολόκληρου πλοίου.

### `Client.java` (JavaFX)
Τρεις σκηνές πάνω στο **ίδιο** `Stage` (δεν ανοίγουν νέα παράθυρα):
`buildSetupScene()` ➜ `buildPlacementScene()` ➜ `buildBattleScene()`.
- Τα grids είναι `GridPane` γεμάτα με `Button`, αποθηκευμένα σε `Map<String, Button>`
  (`placementGridButtons`, `myGridButtons`, `enemyGridButtons`) ώστε η ενημέρωση ενός
  τετραγώνου από μήνυμα του Server να γίνεται σε **O(1)**, χωρίς αναζήτηση στα children.
- Το `isOccupied` (`Set<String>`) κρατάει τοπικά τις κατειλημμένες θέσεις για άμεσο έλεγχο
  επικάλυψης κατά την τοποθέτηση, πριν καν σταλεί κάτι στον Server.
- Τα πλοία «μεταφέρονται» οπτικά από τη σκηνή τοποθέτησης στη σκηνή μάχης αντιγράφοντας το
  κείμενο των κουμπιών μέσω του `isOccupied`.

**Οπτικός κώδικας χρωμάτων:**

| Χρώμα | Σημασία |
|---|---|
| Γαλάζιο | Άγνωστο / νερό |
| Σκούρο γκρι | Δικό μου πλοίο |
| Κόκκινο + `X` | Χτύπημα |
| Σκούρο κόκκινο + γράμμα | Βυθισμένο πλοίο |
| Αόρατο κουμπί | Αστοχία |
| Ανοιχτό πράσινο + γράμμα | Πλοίο που αποκαλύφθηκε στο τέλος και δεν βρέθηκε ποτέ |

### `TerminalClient.java`
Ισοδύναμος client χωρίς γραφικά, χτισμένος γύρω από ένα **state machine**:
`CONNECTING → NAME → SETUP → WAITING → PLACEMENT → BATTLE → GAME_OVER`.
Το ίδιο input (`A5`) ερμηνεύεται διαφορετικά ανάλογα με το state — στο `PLACEMENT` τοποθετεί
πλοίο, στο `BATTLE` πυροβολεί.
Τα πεδία `state` και `myTurn` είναι **`volatile`**, γιατί γράφονται από το listener thread και
διαβάζονται από το main thread της κονσόλας.

### `UIHelper.java`
Αποφυγή διπλού κώδικα ανάμεσα στις σκηνές του GUI:
- `createCommonMenu()` — το `MenuBar` (Help / Exit) που εμφανίζεται και στην τοποθέτηση και στη
  μάχη, με **διαφορετικό κείμενο βοήθειας** ανά φάση μέσω παραμέτρου.
- `showGameOverDialog()` — το τελικό Leaderboard σε `TableView<PlayerStat>`. Δέχεται δύο
  `Runnable` (`onPlayAgain`, `onExit`) ώστε ο helper να μην εξαρτάται από τη λογική του `Client` —
  απλώς εκτελεί ό,τι του δώσουν.

---

## Πολυνηματισμός & Συγχρονισμός

| Thread | Πού | Ρόλος |
|---|---|---|
| Main / Accept | `Server.startServer()` | Δέχεται νέες συνδέσεις |
| ClientHandler × N | `new Thread(player).start()` | Ένα ανά παίκτη, ακούει εντολές |
| PC Turn | `Server.triggerPCTurn()` | Καθυστέρηση 1s ώστε ο bot να «σκέφτεται» ρεαλιστικά |
| Client Listener | `Client` / `TerminalClient` | **Daemon** thread — δεν μπλοκάρει το UI |
| JavaFX Application | `Platform.runLater()` | Κάθε αλλαγή UI εκτελείται εδώ |

### Δύο κρίσιμοι κανόνες

**1. Server-side: `synchronized`**
Όλες οι μέθοδοι που πειράζουν κοινή κατάσταση (`assignRole`, `setGameDimensions`,
`placePlayerShip`, `playerIsReady`, `processShot`, `removePlayer`, `broadcast`) είναι
`synchronized`. Δύο παίκτες μπορούν να στείλουν εντολή **ταυτόχρονα** από διαφορετικά threads· ο
συγχρονισμός εγγυάται ότι το σκορ, η σειρά και τα ταμπλό δεν θα καταστραφούν από race condition.
Το thread του bot κάνει επιπλέον ρητό `synchronized (this)` πριν παίξει.

**2. Client-side: `Platform.runLater()`**
Το JavaFX **απαγορεύει** την τροποποίηση UI από μη-UI thread. Επειδή τα μηνύματα του Server
φτάνουν σε ξεχωριστό listener thread, ολόκληρη η `processServerMessage()` τυλίγεται σε
`Platform.runLater()`, που βάζει την ενημέρωση στην ουρά του JavaFX Application Thread.

---

## Δομές Δεδομένων & Σχεδιαστικές Επιλογές

| Δομή | Πού | Γιατί |
|---|---|---|
| `HashMap<String, ServerShip>` | `ServerBoard.grid` | O(1) εύρεση πλοίου· δεν σπαταλά μνήμη σε κενά |
| `HashMap<String, ShotResult>` | `previousShots` | O(1) έλεγχος διπλής βολής |
| `HashSet<String>` | `ServerShip.occupied/hitCoords` | Χωρίς διπλοεγγραφές· `isSunk()` με απλή σύγκριση μεγεθών |
| `HashSet<String>` | `Server.SelectedCoords` | Ο bot δεν ξαναδιαλέγει σημείο που έχει ήδη παίξει |
| `HashMap<String, Button>` | `Client` grids | Άμεση αντιστοίχιση συντεταγμένης ➜ κουμπί |
| `HashSet<String>` | `Client.isOccupied` | Τοπικός έλεγχος επικάλυψης πριν το δίκτυο |
| `ArrayList<String>` | `readyShipCommands` | Buffer εντολών — αποστολή μαζικά όταν ολοκληρωθούν όλα |
| `enum ShotResult` | `ServerBoard` | Type-safe αποτελέσματα αντί για «μαγικά» strings |
| `enum State` | `TerminalClient` | Καθαρό state machine αντί για πλήθος boolean flags |

**Γιατί String συντεταγμένες (`"A5"`) και όχι `int[2]`;**
Είναι η ίδια μορφή που χρησιμοποιεί ο άνθρωπος, το πρωτόκολλο και το UI. Έτσι δεν χρειάζεται
μετατροπή σε κανένα σημείο της αλυσίδας client ➜ δίκτυο ➜ server ➜ δίκτυο ➜ client.

---

## Διαχείριση Σφαλμάτων & Αποσυνδέσεων

### Επικύρωση σε δύο επίπεδα
Οι διαστάσεις ελέγχονται **και** στον client (άμεση ανάδραση στον χρήστη, χωρίς καθυστέρηση
δικτύου) **και** στον Server (`if (r >= 10 && r <= 15 ...)`) — γιατί ένας τροποποιημένος ή
τερματικός client θα μπορούσε να στείλει οτιδήποτε.

### Σενάρια αποσύνδεσης (`Server.removePlayer()`)

| Πότε | Τι γίνεται |
|---|---|
| **Κατά τη μάχη** | Ο εναπομείνας παίκτης παίρνει `REVEAL_BOARD` + `GAME_OVER ... DISCONNECT` και κερδίζει |
| **Ο Host φεύγει στο lobby** | Ο Guest **προάγεται σε Host**, οι ρυθμίσεις μηδενίζονται, ξανακαλείται `assignRole()` |
| **Ο Guest φεύγει στο lobby** | Ο Host ειδοποιείται και περιμένει νέο αντίπαλο |
| **Άδειο lobby** | **Πλήρες reset**: ταμπλό, σκορ, ρυθμίσεις, μετρητές — ο Server δέχεται νέο παιχνίδι χωρίς επανεκκίνηση |

Το flag `isBattlePhase` είναι αυτό που ξεχωρίζει «έφυγε στη μέση του παιχνιδιού» (= ήττα) από
«έφυγε από το lobby» (= απλή αποχώρηση).

### Ανθεκτικότητα
- `NumberFormatException` πιάνεται παντού όπου γίνεται parsing input χρήστη.
- Τα sockets κλείνονται σε `finally` blocks.
- Ο GUI client ελέγχει `!= null` πριν από κάθε ενημέρωση widget, γιατί ένα μήνυμα μπορεί να φτάσει
  πριν χτιστεί η αντίστοιχη σκηνή.
- Το `mainStage.setOnCloseRequest(e -> disconnect())` εγγυάται καθαρή αποσύνδεση όταν ο χρήστης
  κλείνει το παράθυρο με το X.

---

## Οδηγός Χρήσης TerminalClient

### Εντολές

| Φάση | Εντολή | Παράδειγμα |
|---|---|---|
| NAME | `<όνομα>` | `Giorgos` |
| SETUP | `UPDATE <r> <c> <opp> <end>` | `UPDATE 12 12 Human Until_End` |
| SETUP | `SUBMIT <r> <c> <opp> <end>` | `SUBMIT 10 10 PC 40` |
| PLACEMENT | `<συντεταγμένη> <H\|V>` | `A5 H` |
| PLACEMENT | `random` | `random` |
| BATTLE | `<συντεταγμένη>` | `B4` |
| BATTLE | `help` | `help` |
| Οποτεδήποτε | `exit` | `exit` |

> Το `UPDATE` δείχνει τις ρυθμίσεις στον Guest χωρίς να τις κλειδώνει· το `SUBMIT` τις
> οριστικοποιεί και ξεκινάει τη φάση τοποθέτησης.
> Το `random` μπορεί να δοθεί και **στη μέση** της τοποθέτησης: τοποθετεί αυτόματα μόνο τα πλοία
> που απομένουν από το `currentShipIndex` και μετά.

### Σύμβολα Ταμπλό

```
    1  2  3  4  5  6  7  8  9  10
  ------------------------------
A | .  .  o  .  .  .  .  .  .  .
B | .  x  .  .  .  .  .  .  .  .
C | .  xD xD xD .  .  .  .  .  .
D | .  .  .  .  .  .  .  .  .  .
```

| Σύμβολο | Σημασία |
|---|---|
| `.` | Άγνωστο (fog of war) |
| `o` | Αστοχία |
| `x` | Χτύπημα |
| `xA` / `xD` / `xS` | Βυθισμένο πλοίο με το γράμμα του τύπου |
| `A` / `D` / `S` | Δικό μου πλοίο (μόνο στο δικό μου ταμπλό) |

---

## Ακαδημαϊκό Πλαίσιο

Το project αναπτύχθηκε στο πλαίσιο μαθήματος Προηγμένα Θέματα Προγραμματισμού και καλύπτει:

- **OOP:** encapsulation, διαχωρισμός μοντέλου/λογικής/παρουσίασης, `Runnable`, `enum`, static
  nested class (`PlayerStat`), επαναχρησιμοποίηση κώδικα μέσω `UIHelper`
- **Δικτύωση:** `ServerSocket` / `Socket`, `PrintWriter` / `Scanner`, σχεδίαση πρωτοκόλλου κειμένου
- **Πολυνηματισμός:** threads ανά client, `synchronized`, `volatile`, daemon threads,
  `Platform.runLater()`
- **Δομές δεδομένων:** `HashMap`, `HashSet`, `ArrayList` με τεκμηριωμένη επιλογή για O(1) πρόσβαση
- **JavaFX:** `Scene` switching, `GridPane`, `Dialog`, `TableView`, `MenuBar`, property listeners