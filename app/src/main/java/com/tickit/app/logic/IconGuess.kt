package com.tickit.app.logic

/**
 * Picks a symbol for a task from the words in its title,
 * e.g. "Book MOT" -> car, "Buy milk" -> shop, "Paint the hall" -> decorate.
 * Order matters: more specific groups come first ("walk the dog" is pets, not fitness).
 */
object IconGuess {
    val keywords: List<Pair<String, List<String>>> = listOf(
        "pets" to listOf("dog", "dogs", "cat", "cats", "pet", "pets", "vet", "puppy", "kitten", "fish tank", "litter"),
        "car" to listOf("car", "cars", "mot", "petrol", "diesel", "fuel", "tyre", "tyres", "tire", "tires", "service the", "valet", "car wash", "parking", "vehicle", "van", "insurance renewal car", "garage appointment", "oil change"),
        "health" to listOf("doctor", "doctors", "gp", "dentist", "prescription", "pharmacy", "chemist", "hospital", "meds", "medicine", "tablets", "optician", "physio", "vaccine", "jab", "checkup", "check-up"),
        "money" to listOf("pay", "bill", "bills", "bank", "tax", "invoice", "money", "budget", "insurance", "council", "rent", "mortgage", "loan", "refund", "transfer", "savings"),
        "gift" to listOf("birthday", "present", "presents", "gift", "gifts", "party", "anniversary", "christmas", "xmas", "card for", "wedding"),
        "decorate" to listOf("paint", "painting", "decorate", "decorating", "wallpaper", "diy", "curtains", "shelf", "shelves", "furniture", "redecorate", "tiles", "tiling", "sand", "varnish"),
        "repair" to listOf("fix", "repair", "plumber", "boiler", "electrician", "broken", "leak", "drill", "builder", "handyman", "replace"),
        "garden" to listOf("garden", "plant", "plants", "lawn", "mow", "grass", "weed", "weeds", "hedge", "flowers", "seeds", "greenhouse", "allotment"),
        "laundry" to listOf("laundry", "washing", "ironing", "iron", "clothes", "dry cleaning", "towels", "bedding", "sheets"),
        "food" to listOf("cook", "cooking", "dinner", "lunch", "breakfast", "recipe", "meal", "meals", "bake", "baking", "takeaway", "restaurant"),
        "shop" to listOf("shop", "shopping", "buy", "groceries", "grocery", "supermarket", "tesco", "asda", "aldi", "lidl", "sainsburys", "morrisons", "milk", "bread", "eggs", "order", "amazon", "return", "collect"),
        "house" to listOf("house", "home", "clean", "cleaning", "tidy", "hoover", "vacuum", "bins", "bin", "dishes", "dishwasher", "garage", "loft", "kitchen", "bathroom", "bedroom", "declutter", "mop", "dust"),
        "travel" to listOf("holiday", "flight", "flights", "travel", "trip", "passport", "hotel", "train", "airport", "pack", "packing", "visa", "booking"),
        "school" to listOf("school", "homework", "study", "exam", "exams", "college", "uni", "university", "kids", "nursery", "revise", "lesson"),
        "work" to listOf("work", "meeting", "report", "boss", "project", "office", "presentation", "deadline", "client", "interview", "cv"),
        "fitness" to listOf("gym", "run", "running", "walk", "exercise", "workout", "swim", "swimming", "yoga", "bike", "cycle", "football", "training"),
        "call" to listOf("call", "phone", "ring", "text", "facetime", "whatsapp"),
        "email" to listOf("email", "emails", "reply", "message", "letter", "post", "send", "write to"),
        "reminder" to listOf("remind", "reminder", "remember", "don't forget", "dont forget"),
        "event" to listOf("appointment", "event", "meet", "concert", "match", "tickets", "book"),
    )

    /** Every key in display order (used for the picker). */
    val allKeys: List<String> = keywords.map { it.first } + "task"

    private val odd = Regex("[^a-z0-9' -]")
    private val spaces = Regex("\\s+")

    /** Lower case, no punctuation, a space at each end, so whole words can be looked up. */
    fun normalise(title: String): String = " " + title.lowercase().replace(odd, " ").trim().replace(spaces, " ") + " "

    fun guess(title: String): String {
        val text = normalise(title)
        for ((key, words) in keywords) {
            if (words.any { text.contains(" $it ") }) return key
        }
        return "task"
    }

    fun iconFor(task: com.tickit.app.data.Task): String = task.icon ?: guess(task.title)
}
