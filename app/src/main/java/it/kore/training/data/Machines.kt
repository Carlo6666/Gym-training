package it.kore.training.data

/**
 * Macchinari e attrezzi che si trovano in palestra, collegati agli esercizi del catalogo.
 * Serve alla funzione "Fotografa il macchinario": il riconoscimento restituisce l'id di una voce
 * di questa lista e l'app mostra gli esercizi che si fanno con quell'attrezzo.
 *
 * [exerciseIds] vuoto = attrezzo riconoscibile ma senza un esercizio KORE dedicato: in quel caso
 * l'app propone gli esercizi del catalogo per lo stesso muscolo ([muscle]).
 * Tenere allineata con MACHINES in ios/data.js.
 */
data class Machine(
    val id: String,
    val name: String,
    /** Descrizione visiva breve: aiuta il riconoscimento e chi sceglie a mano. */
    val looks: String,
    val exerciseIds: List<String>,
    val muscle: Muscle? = null,
    val note: String = ""
)

object Machines {
    val all: List<Machine> = listOf(
        Machine("chest_press", "Chest press", "seduta con schienale verticale e due maniglie davanti al petto da spingere in avanti", listOf("chest_press")),
        Machine("pec_deck", "Pectoral machine (butterfly)", "seduta con due bracci o maniglie ai lati che si chiudono davanti al petto", listOf("pec_deck", "alzate_post"),
            note = "Seduto al contrario, con il petto contro lo schienale, diventa la macchina per le alzate posteriori."),
        Machine("lat_machine", "Lat machine", "seduta con cuscini per bloccare le cosce e una barra lunga appesa a un cavo dall'alto", listOf("lat_machine", "lat_stretta", "pullover_cavo")),
        Machine("pulley", "Pulley basso", "panca lunga bassa con poggiapiedi e un cavo che parte in basso davanti", listOf("pulley")),
        Machine("cavi", "Stazione ai cavi (croce cavi)", "una o due colonne con pacco pesi e carrucole regolabili in altezza, maniglie o corda", listOf("croci_cavi", "pushdown", "face_pull", "alzate_cavo", "estensioni_sopra", "crunch_cavo", "pullover_cavo")),
        Machine("pressa", "Pressa 45° (leg press)", "seduta reclinata con una grande pedana inclinata da spingere con i piedi su binari a 45°", listOf("pressa")),
        Machine("hack_squat", "Hack squat", "pedana inclinata con imbottiture per le spalle e schienale che scorre su binari", listOf("hack_squat")),
        Machine("leg_extension", "Leg extension", "seduta con un rullo imbottito davanti alle caviglie da sollevare stendendo le gambe", listOf("leg_extension")),
        Machine("leg_curl", "Leg curl", "macchina sdraiata a pancia in giù o seduta con un rullo dietro alle caviglie da piegare", listOf("leg_curl")),
        Machine("calf_piedi", "Calf machine in piedi", "imbottiture sopra le spalle e un gradino per le punte dei piedi", listOf("calf_piedi")),
        Machine("calf_seduto", "Calf machine seduto", "seduta bassa con un cuscino sopra le ginocchia e un gradino per le punte", listOf("calf_seduto")),
        Machine("rack", "Rack / gabbia squat", "struttura a gabbia con montanti, ganci regolabili e barre di sicurezza per il bilanciere", listOf("squat", "military", "rematore_bil")),
        Machine("panca_piana", "Panca piana con supporti", "panca orizzontale con due supporti verticali per appoggiare il bilanciere", listOf("panca_piana", "panca_stretta")),
        Machine("panca_inclinata", "Panca inclinata con supporti", "panca con schienale inclinato fisso e supporti per il bilanciere", listOf("panca_inclinata_bil")),
        Machine("panca_regolabile", "Panca regolabile", "panca singola con schienale a inclinazione regolabile, senza supporti per bilanciere", listOf("panca_inclinata_man", "panca_piana_man", "lento_man", "croci_man", "curl_inclinata", "rematore_man", "hip_thrust")),
        Machine("scott", "Panca Scott", "seduta con un leggio inclinato imbottito su cui appoggiare le braccia", listOf("curl_scott")),
        Machine("torre", "Torre trazioni e parallele", "struttura alta con sbarra per trazioni, maniglie parallele e schienale per sollevare le gambe", listOf("trazioni", "dip", "leg_raise")),
        Machine("manubri", "Rastrelliera manubri", "file di manubri su una rastrelliera", listOf("curl_man", "hammer", "alzate_laterali", "alzate_post", "affondi", "curl_concentrato", "rematore_man")),
        Machine("bilanciere", "Bilanciere e pedana", "bilanciere olimpico con dischi, spesso su una pedana a terra", listOf("stacco", "stacco_rumeno", "rematore_bil", "curl_bil", "hip_thrust", "french_press")),

        // riconoscibili ma senza un esercizio KORE dedicato: si propongono quelli dello stesso muscolo
        Machine("smith", "Multipower (Smith machine)", "bilanciere fissato a due binari verticali con ganci di sicurezza", listOf("squat", "panca_piana", "panca_inclinata_bil", "military"),
            note = "Nel catalogo ci sono le versioni con bilanciere libero: il movimento è lo stesso, ma qui il bilanciere scorre guidato."),
        Machine("shoulder_press", "Shoulder press (macchina)", "seduta con maniglie all'altezza delle spalle da spingere verso l'alto", emptyList(), Muscle.SPALLE),
        Machine("row_machine", "Rematore a macchina", "seduta con appoggio per il petto e maniglie davanti da tirare verso di sé", emptyList(), Muscle.DORSO),
        Machine("abductor", "Abductor / adductor", "seduta con imbottiture all'esterno o all'interno delle ginocchia da aprire o chiudere", emptyList(), Muscle.FEMORALI),
        Machine("glute", "Glute machine / kickback", "macchina con appoggio per busto e una pedana da spingere indietro con una gamba", emptyList(), Muscle.FEMORALI),
        Machine("ab_crunch", "Macchina addominali", "seduta con imbottiture sul petto o maniglie sopra le spalle da piegare in avanti", emptyList(), Muscle.ADDOME),
        Machine("cardio", "Attrezzo cardio", "tapis roulant, cyclette, ellittica, vogatore o stepper", emptyList(),
            note = "Gli attrezzi cardio non hanno serie e carichi: usali per il riscaldamento o registra l'attività in Salute e attività.")
    )

    private val byId = all.associateBy { it.id }

    fun find(id: String): Machine? = byId[id]

    /** Esercizi da proporre per un macchinario: quelli dedicati, altrimenti quelli dello stesso muscolo. */
    fun exercisesFor(m: Machine): List<Exercise> {
        val own = m.exerciseIds.mapNotNull { Exercises.find(it) }
        if (own.isNotEmpty()) return own
        val muscle = m.muscle ?: return emptyList()
        return Exercises.all.filter { it.muscle == muscle && it.equipment in setOf(Equipment.MACCHINA, Equipment.CAVI) }
            .ifEmpty { Exercises.all.filter { it.muscle == muscle } }
    }

    /** true se il macchinario ha esercizi dedicati nel catalogo (non solo "simili"). */
    fun hasOwnExercises(m: Machine): Boolean = m.exerciseIds.isNotEmpty()
}
