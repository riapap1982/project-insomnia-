package app.projectinsomnia

import java.util.Locale

/** One word in the three app languages. */
data class Word(val de: String, val en: String, val el: String) {
    fun inLang(lang: Lang): String = when (lang) {
        Lang.DE -> de
        Lang.EN -> en
        Lang.EL -> el
    }
}

data class Category(
    val id: String,
    val icon: String,
    val names: Map<Lang, String>,
    val locked: Boolean,
    val words: List<Word>,
)

enum class Lang(val code: String, val flag: String, val locale: Locale) {
    EL("el", "🇬🇷", Locale("el", "GR")),
    DE("de", "🇩🇪", Locale.GERMANY),
    EN("en", "🇬🇧", Locale.UK);

    companion object {
        fun of(code: String?): Lang = entries.firstOrNull { it.code == code } ?: DE
    }
}

object Vocab {
    private fun w(de: String, en: String, el: String) = Word(de, en, el)

    val categories: List<Category> = listOf(
        Category(
            "fruits", "🍎",
            mapOf(Lang.DE to "Früchte", Lang.EN to "Fruits", Lang.EL to "Φρούτα"), false,
            listOf(
                w("der Apfel", "apple", "μήλο"),
                w("die Banane", "banana", "μπανάνα"),
                w("die Orange", "orange", "πορτοκάλι"),
                w("die Birne", "pear", "αχλάδι"),
                w("der Pfirsich", "peach", "ροδάκινο"),
                w("die Erdbeere", "strawberry", "φράουλα"),
                w("die Kirsche", "cherry", "κεράσι"),
                w("die Traube", "grape", "σταφύλι"),
                w("die Ananas", "pineapple", "ανανάς"),
                w("die Zitrone", "lemon", "λεμόνι"),
                w("die Limette", "lime", "λάιμ"),
                w("die Wassermelone", "watermelon", "καρπούζι"),
                w("die Honigmelone", "melon", "πεπόνι"),
                w("die Mango", "mango", "μάνγκο"),
                w("die Kiwi", "kiwi", "ακτινίδιο"),
                w("die Pflaume", "plum", "δαμάσκηνο"),
                w("die Himbeere", "raspberry", "βατόμουρο"),
                w("die Brombeere", "blackberry", "μαύρο μούρο"),
                w("die Aprikose", "apricot", "βερίκοκο"),
                w("die Feige", "fig", "σύκο"),
            ),
        ),
        Category(
            "vegetables", "🥕",
            mapOf(Lang.DE to "Gemüse", Lang.EN to "Vegetables", Lang.EL to "Λαχανικά"), false,
            listOf(
                w("die Kartoffel", "potato", "πατάτα"),
                w("die Tomate", "tomato", "ντομάτα"),
                w("die Gurke", "cucumber", "αγγούρι"),
                w("die Zwiebel", "onion", "κρεμμύδι"),
                w("die Karotte", "carrot", "καρότο"),
                w("der Knoblauch", "garlic", "σκόρδο"),
                w("der Kopfsalat", "lettuce", "μαρούλι"),
                w("der Spinat", "spinach", "σπανάκι"),
                w("die Paprika", "bell pepper", "πιπεριά"),
                w("der Brokkoli", "broccoli", "μπρόκολο"),
                w("der Blumenkohl", "cauliflower", "κουνουπίδι"),
                w("die Zucchini", "zucchini", "κολοκυθάκι"),
                w("der Kürbis", "pumpkin", "κολοκύθα"),
                w("der Pilz", "mushroom", "μανιτάρι"),
                w("die Bohne", "bean", "φασόλι"),
                w("die Erbse", "pea", "μπιζέλι"),
                w("der Mais", "corn", "καλαμπόκι"),
                w("die Rote Bete", "beetroot", "παντζάρι"),
                w("der Rettich", "radish", "ραπανάκι"),
                w("der Weißkohl", "cabbage", "λάχανο"),
                w("der Porree", "leek", "πράσο"),
                w("die Aubergine", "eggplant", "μελιτζάνα"),
                w("der Spargel", "asparagus", "σπαράγγι"),
                w("der Sellerie", "celery", "σέλερι"),
                w("der Fenchel", "fennel", "μάραθο"),
            ),
        ),
        Category(
            "furniture", "🪑",
            mapOf(Lang.DE to "Möbel", Lang.EN to "Furniture", Lang.EL to "Έπιπλα"), false,
            listOf(
                w("der Tisch", "table", "τραπέζι"),
                w("der Stuhl", "chair", "καρέκλα"),
                w("das Bett", "bed", "κρεβάτι"),
                w("der Schrank", "cabinet", "ντουλάπα"),
                w("die Kommode", "chest of drawers", "συρταριέρα"),
                w("das Sofa", "sofa", "καναπές"),
                w("das Regal", "shelf", "ράφι"),
                w("der Schreibtisch", "desk", "γραφείο"),
                w("die Lampe", "lamp", "λάμπα"),
                w("der Sessel", "armchair", "πολυθρόνα"),
                w("der Spiegel", "mirror", "καθρέφτης"),
                w("die Tür", "door", "πόρτα"),
                w("der Teppich", "carpet", "χαλί"),
                w("das Bücherregal", "bookshelf", "βιβλιοθήκη"),
                w("die Stehlampe", "floor lamp", "φωτιστικό δαπέδου"),
                w("der Nachttisch", "nightstand", "κομοδίνο"),
                w("der Kleiderschrank", "wardrobe", "ντουλάπα ρούχων"),
                w("der Hocker", "stool", "σκαμπό"),
                w("das Kissen", "pillow", "μαξιλάρι"),
                w("die Wanduhr", "wall clock", "ρολόι τοίχου"),
            ),
        ),
        Category("numbers", "🔢", mapOf(Lang.DE to "Zahlen", Lang.EN to "Numbers", Lang.EL to "Αριθμοί"), true, emptyList()),
        Category("colors", "🎨", mapOf(Lang.DE to "Farben", Lang.EN to "Colors", Lang.EL to "Χρώματα"), true, emptyList()),
        Category("food", "🍽️", mapOf(Lang.DE to "Essen & Trinken", Lang.EN to "Food & Drink", Lang.EL to "Φαγητό & Ποτό"), true, emptyList()),
        Category("body", "🧍", mapOf(Lang.DE to "Körper", Lang.EN to "Body", Lang.EL to "Σώμα"), true, emptyList()),
        Category("travel", "✈️", mapOf(Lang.DE to "Reisen", Lang.EN to "Travel", Lang.EL to "Ταξίδια"), true, emptyList()),
        Category("verbs", "🏃", mapOf(Lang.DE to "Verben", Lang.EN to "Verbs", Lang.EL to "Ρήματα"), true, emptyList()),
    )

    fun word(key: String): Word? {
        val parts = key.split(":")
        if (parts.size != 2) return null
        val cat = categories.firstOrNull { it.id == parts[0] } ?: return null
        return cat.words.getOrNull(parts[1].toIntOrNull() ?: return null)
    }

    fun key(cat: Category, index: Int) = "${cat.id}:$index"
}
