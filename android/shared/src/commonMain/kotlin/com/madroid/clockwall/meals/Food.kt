package com.madroid.clockwall.meals

/*
 * Food balance for the meal plan (Android only): food groups after ICMR-NIN's "My Plate for the Day" (Dietary
 * Guidelines for Indians, 2024), with greens and millets called out. ClockWall counts groups, never grams: portions
 * differ, and it's a nudge towards a varied week, not diet or medical advice. Everything here runs on the tablet.
 */

enum class FoodGroup(val key: String, val label: String) {
    GRAIN("grain", "Rice & grains"), MILLET("millet", "Millets"), DAL("dal", "Dal & pulses"), MILK("milk", "Curd & milk"),
    VEG("veg", "Vegetables"), GREEN("green", "Greens"), FRUIT("fruit", "Fruit"), NUT("nut", "Nuts & seeds"), EGG("egg", "Egg, fish, meat");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

/** Where an item goes on the plate, as the picker groups its tiles. */
enum class Part(val label: String) { BASE("Rice & tiffin"), GRAVY("Sambar, rasam, kuzhambu"), VEG("Poriyal, palya, thoran"), SIDE("On the side") }

/** Which dish names the picker starts with and guesses from. [label] is what Settings shows. */
enum class Cuisine(val key: String, val label: String) {
    SOUTH("south", "South Indian"), NORTH("north", "North Indian"), GENERAL("general", "General");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key }

        /**
         * From the wall's location: South Indian inside a box around Karnataka, Tamil Nadu, Kerala, Andhra Pradesh
         * and Telangana (8–20° N, 74–84.5° E; rough at the edges), North Indian elsewhere in India, else General.
         */
        fun fromLocation(lat: Double?, lon: Double?): Cuisine {
            if (lat == null || lon == null) return GENERAL
            if (lat in 8.0..20.0 && lon in 74.0..84.5) return SOUTH
            if (lat in 6.0..37.5 && lon in 68.0..97.5) return NORTH
            return GENERAL
        }
    }
}

object Food {
    private val G = FoodGroup.entries.associateBy { it.key }
    private fun g(vararg k: String) = k.map { G.getValue(it) }.toSet()

    /**
     * Words in a dish's name and the groups they bring, across Tamil, Kannada, Telugu, Malayalam and Hindi names.
     * Several can match ("keerai kootu": greens and dal); the first [Part] that matches wins.
     */
    private val WORDS: List<Triple<String, Set<FoodGroup>, Part?>> = listOf(
        // Greens first, so "keerai kootu" is greens as well as dal
        Triple("keerai kootu", g("green", "dal"), Part.GRAVY), Triple("kadhi", g("milk", "dal"), Part.GRAVY),
        Triple("moringa", g("green"), Part.VEG), Triple("keerai", g("green"), Part.VEG), Triple("cheera", g("green"), Part.VEG), Triple("thotakura", g("green"), Part.VEG),
        Triple("palakura", g("green"), Part.VEG), Triple("gongura", g("green"), Part.VEG), Triple("soppu", g("green"), Part.VEG),
        Triple("methi", g("green"), Part.VEG), Triple("menthya", g("green"), Part.VEG), Triple("palak", g("green"), Part.VEG),
        Triple("saag", g("green"), Part.VEG), Triple("spinach", g("green"), Part.VEG), Triple("murungai ilai", g("green"), Part.VEG),
        Triple("drumstick leaves", g("green"), Part.VEG), Triple("greens", g("green"), Part.VEG), Triple("molagootal", g("dal", "green"), Part.GRAVY),
        // Millets
        Triple("ragi", g("millet"), Part.BASE), Triple("nachni", g("millet"), Part.BASE), Triple("jowar", g("millet"), Part.BASE),
        Triple("jolada", g("millet"), Part.BASE), Triple("bajra", g("millet"), Part.BASE), Triple("thinai", g("millet"), Part.BASE),
        Triple("samai", g("millet"), Part.BASE), Triple("varagu", g("millet"), Part.BASE), Triple("kambu", g("millet"), Part.BASE),
        Triple("korra", g("millet"), Part.BASE), Triple("millet", g("millet"), Part.BASE), Triple("mudde", g("millet"), Part.BASE),
        // Sambar, rasam, kuzhambu and dal dishes
        Triple("sambar", g("dal", "veg"), Part.GRAVY), Triple("sambhar", g("dal", "veg"), Part.GRAVY), Triple("huli", g("dal", "veg"), Part.GRAVY),
        Triple("kootu", g("dal", "veg"), Part.GRAVY), Triple("koottu", g("dal", "veg"), Part.GRAVY), Triple("pappu", g("dal"), Part.GRAVY),
        Triple("rasam", g("dal"), Part.GRAVY), Triple("saaru", g("dal"), Part.GRAVY), Triple("charu", g("dal"), Part.GRAVY),
        Triple("mor kuzhambu", g("milk", "veg"), Part.GRAVY), Triple("majjige huli", g("milk", "veg"), Part.GRAVY),
        Triple("kuzhambu", g("veg"), Part.GRAVY), Triple("kulambu", g("veg"), Part.GRAVY), Triple("gojju", g("veg"), Part.GRAVY),
        Triple("pulusu", g("veg"), Part.GRAVY), Triple("kurma", g("veg", "nut"), Part.GRAVY), Triple("korma", g("veg", "nut"), Part.GRAVY),
        Triple("stew", g("veg", "milk"), Part.GRAVY), Triple("ishtu", g("veg", "milk"), Part.GRAVY), Triple("dal", g("dal"), Part.GRAVY),
        Triple("dhal", g("dal"), Part.GRAVY), Triple("rajma", g("dal"), Part.GRAVY), Triple("chole", g("dal"), Part.GRAVY),
        Triple("chana", g("dal"), Part.GRAVY), Triple("kadala", g("dal"), Part.GRAVY), Triple("sundal", g("dal"), Part.SIDE),
        Triple("kosambari", g("dal", "veg"), Part.SIDE), Triple("usili", g("dal", "veg"), Part.VEG), Triple("pesarattu", g("dal"), Part.BASE),
        Triple("adai", g("dal", "grain"), Part.BASE), Triple("pongal", g("grain", "dal", "milk"), Part.BASE), Triple("bisi bele", g("grain", "dal", "veg"), Part.BASE),
        Triple("khichdi", g("grain", "dal"), Part.BASE), Triple("sprouts", g("dal"), Part.SIDE), Triple("moong", g("dal"), Part.SIDE),
        Triple("vada", g("dal"), Part.SIDE), Triple("vadai", g("dal"), Part.SIDE), Triple("idli", g("grain", "dal"), Part.BASE),
        Triple("dosa", g("grain", "dal"), Part.BASE), Triple("dosai", g("grain", "dal"), Part.BASE), Triple("paniyaram", g("grain", "dal"), Part.BASE),
        // Egg, fish, meat
        Triple("egg", g("egg"), Part.SIDE), Triple("mutta", g("egg"), Part.SIDE), Triple("motte", g("egg"), Part.SIDE), Triple("anda", g("egg"), Part.SIDE),
        Triple("fish", g("egg"), Part.GRAVY), Triple("meen", g("egg"), Part.GRAVY), Triple("chepa", g("egg"), Part.GRAVY), Triple("prawn", g("egg"), Part.GRAVY),
        Triple("chicken", g("egg"), Part.GRAVY), Triple("kozhi", g("egg"), Part.GRAVY), Triple("mutton", g("egg"), Part.GRAVY), Triple("kheema", g("egg"), Part.GRAVY),
        // Curd and milk
        Triple("curd rice", g("grain", "milk"), Part.BASE), Triple("thayir sadam", g("grain", "milk"), Part.BASE), Triple("mosaru", g("milk"), Part.SIDE),
        Triple("thayir", g("milk"), Part.SIDE), Triple("perugu", g("milk"), Part.SIDE), Triple("curd", g("milk"), Part.SIDE), Triple("yogurt", g("milk"), Part.SIDE),
        Triple("raita", g("milk", "veg"), Part.SIDE), Triple("pachadi", g("milk", "veg"), Part.SIDE), Triple("buttermilk", g("milk"), Part.SIDE),
        Triple("majjige", g("milk"), Part.SIDE), Triple("mor", g("milk"), Part.SIDE), Triple("paneer", g("milk"), Part.GRAVY), Triple("milk", g("milk"), Part.SIDE),
        Triple("payasam", g("milk", "nut"), Part.SIDE), Triple("kheer", g("milk", "nut"), Part.SIDE),
        // Vegetables and vegetable dishes
        Triple("poriyal", g("veg"), Part.VEG), Triple("palya", g("veg"), Part.VEG), Triple("thoran", g("veg", "nut"), Part.VEG),
        Triple("avial", g("veg", "milk", "nut"), Part.VEG), Triple("aviyal", g("veg", "milk", "nut"), Part.VEG), Triple("olan", g("veg", "dal"), Part.VEG),
        Triple("erissery", g("veg", "dal"), Part.VEG), Triple("kootan", g("veg"), Part.VEG), Triple("curry", g("veg"), Part.GRAVY),
        Triple("fry", g("veg"), Part.VEG), Triple("vepudu", g("veg"), Part.VEG), Triple("koora", g("veg"), Part.VEG), Triple("sabzi", g("veg"), Part.VEG),
        Triple("bhaji", g("veg"), Part.VEG), Triple("aloo", g("veg"), Part.VEG), Triple("salad", g("veg"), Part.SIDE), Triple("kachumber", g("veg"), Part.SIDE),
        Triple("murungakkai", g("veg"), Part.VEG), Triple("drumstick", g("veg"), Part.VEG), Triple("vendakkai", g("veg"), Part.VEG),
        Triple("bendekai", g("veg"), Part.VEG), Triple("bhindi", g("veg"), Part.VEG), Triple("okra", g("veg"), Part.VEG), Triple("kathirikai", g("veg"), Part.VEG),
        Triple("brinjal", g("veg"), Part.VEG), Triple("baingan", g("veg"), Part.VEG), Triple("beans", g("veg"), Part.VEG), Triple("cabbage", g("veg"), Part.VEG),
        Triple("carrot", g("veg"), Part.VEG), Triple("beetroot", g("veg"), Part.VEG), Triple("potato", g("veg"), Part.VEG), Triple("pumpkin", g("veg"), Part.VEG),
        Triple("poosanikai", g("veg"), Part.VEG), Triple("sorakkai", g("veg"), Part.VEG), Triple("bottle gourd", g("veg"), Part.VEG), Triple("lauki", g("veg"), Part.VEG),
        Triple("pavakkai", g("veg"), Part.VEG), Triple("bitter gourd", g("veg"), Part.VEG), Triple("chow chow", g("veg"), Part.VEG), Triple("cauliflower", g("veg"), Part.VEG),
        Triple("gobi", g("veg"), Part.VEG), Triple("peas", g("veg"), Part.VEG), Triple("tomato", g("veg"), Part.SIDE), Triple("mixed veg", g("veg"), Part.VEG),
        Triple("vegetable", g("veg"), Part.VEG), Triple("veg ", g("veg"), Part.VEG), Triple("upma", g("grain", "veg"), Part.BASE), Triple("poha", g("grain", "veg"), Part.BASE),
        Triple("aval", g("grain"), Part.BASE), Triple("avalakki", g("grain"), Part.BASE), Triple("masala dosa", g("grain", "dal", "veg"), Part.BASE),
        // Nuts, seeds and chutneys
        Triple("chutney", g("nut"), Part.SIDE), Triple("chammanthi", g("nut"), Part.SIDE), Triple("peanut", g("nut"), Part.SIDE), Triple("groundnut", g("nut"), Part.SIDE),
        Triple("kadalekai", g("nut"), Part.SIDE), Triple("coconut", g("nut"), Part.SIDE), Triple("sesame", g("nut"), Part.SIDE), Triple("ellu", g("nut"), Part.SIDE),
        Triple("podi", g("nut", "dal"), Part.SIDE), Triple("cashew", g("nut"), Part.SIDE), Triple("almond", g("nut"), Part.SIDE), Triple("nuts", g("nut"), Part.SIDE),
        Triple("lemon rice", g("grain", "nut"), Part.BASE), Triple("puliyogare", g("grain", "nut"), Part.BASE), Triple("puliyodarai", g("grain", "nut"), Part.BASE),
        // Fruit
        Triple("banana", g("fruit"), Part.SIDE), Triple("pazham", g("fruit"), Part.SIDE), Triple("mango", g("fruit"), Part.SIDE), Triple("papaya", g("fruit"), Part.SIDE),
        Triple("guava", g("fruit"), Part.SIDE), Triple("orange", g("fruit"), Part.SIDE), Triple("apple", g("fruit"), Part.SIDE), Triple("pomegranate", g("fruit"), Part.SIDE),
        Triple("grapes", g("fruit"), Part.SIDE), Triple("watermelon", g("fruit"), Part.SIDE), Triple("chikoo", g("fruit"), Part.SIDE), Triple("fruit", g("fruit"), Part.SIDE),
        // Grains and breads
        Triple("rice", g("grain"), Part.BASE), Triple("sadam", g("grain"), Part.BASE), Triple("annam", g("grain"), Part.BASE), Triple("anna", g("grain"), Part.BASE),
        Triple("bath", g("grain"), Part.BASE), Triple("biryani", g("grain"), Part.BASE), Triple("pulao", g("grain"), Part.BASE), Triple("chapati", g("grain"), Part.BASE),
        Triple("chapathi", g("grain"), Part.BASE), Triple("roti", g("grain"), Part.BASE), Triple("phulka", g("grain"), Part.BASE), Triple("paratha", g("grain"), Part.BASE),
        Triple("parotta", g("grain"), Part.BASE), Triple("puri", g("grain"), Part.BASE), Triple("poori", g("grain"), Part.BASE), Triple("appam", g("grain"), Part.BASE),
        Triple("idiyappam", g("grain"), Part.BASE), Triple("puttu", g("grain"), Part.BASE), Triple("semiya", g("grain"), Part.BASE), Triple("rava", g("grain"), Part.BASE),
        Triple("oats", g("grain"), Part.BASE), Triple("bread", g("grain"), Part.BASE), Triple("toast", g("grain"), Part.BASE), Triple("pasta", g("grain"), Part.BASE),
        Triple("noodle", g("grain"), Part.BASE), Triple("sandwich", g("grain", "veg"), Part.BASE), Triple("pizza", g("grain", "milk"), Part.BASE),
    )

    /** The groups a dish's name suggests, and where it goes on a plate (the part of the first word that matches). */
    fun guess(name: String): Pair<Set<FoodGroup>, Part> {
        val n = " " + name.lowercase().replace(Regex("[^a-z ]"), " ").replace(Regex("\\s+"), " ").trim() + " "
        // Whole words (or their plural), and for words of 4 letters or more, the start of a word ("kadalai", "curds");
        // never the middle of one, so "kosambari" isn't sambar and "moringa" isn't mor.
        fun has(w: String): Boolean {
            val word = w.trim()
            if (n.contains(" $word ") || n.contains(" ${word}s ")) return true
            return word.length >= 4 && n.contains(" $word")
        }
        val hits = WORDS.filter { (w, _, _) -> has(w) }
        val groups = hits.flatMap { it.second }.toSet()
        // "Curd rice" is a base, not a side: the longest word that matches says where it goes. But a vegetable or
        // side with a gravy word ("palak dal", "tomato rasam") goes with the gravies.
        val longest = hits.maxByOrNull { it.first.length }?.third ?: Part.SIDE
        val part = if ((longest == Part.VEG || longest == Part.SIDE) && hits.any { it.third == Part.GRAVY }) Part.GRAVY else longest
        return groups to part
    }

    /** The groups of one item: the household's own answer when they gave one, else the guess. */
    fun groupsOf(item: String, dishes: List<Dish>): Set<FoodGroup> =
        dishes.firstOrNull { it.name.equals(item.trim(), true) }?.groups ?: guess(item).first

    /** A plate's groups: all its items together. Leftovers count as the dish they were; takeaway and the like, nothing. */
    fun groupsOf(meal: Meal, dishes: List<Dish>): Set<FoodGroup> = when (meal.kind) {
        Kind.DISH -> meal.items.flatMap { groupsOf(it, dishes) }.toSet()
        Kind.LEFTOVERS -> Meal(meal.leftoversOf).items.flatMap { groupsOf(it, dishes) }.toSet()
        else -> emptySet()
    }

    /** The items the picker starts with for [cuisine], before the household has favourites of its own. */
    fun starters(cuisine: Cuisine): List<String> = when (cuisine) {
        Cuisine.SOUTH -> listOf(
            "Rice", "Idli", "Dosa", "Chapati", "Ragi mudde", "Curd rice", "Pongal", "Upma", "Pesarattu",
            "Sambar", "Rasam", "Mor kuzhambu", "Keerai kootu", "Kurma",
            "Beans poriyal", "Cabbage thoran", "Avial", "Keerai masiyal", "Carrot palya",
            "Curd", "Coconut chutney", "Kosambari", "Sundal", "Banana", "Boiled egg", "Papaya",
        )
        Cuisine.NORTH -> listOf(
            "Rice", "Roti", "Paratha", "Poha", "Khichdi", "Jowar roti",
            "Dal", "Rajma", "Chole", "Paneer curry", "Kadhi",
            "Aloo gobi", "Bhindi sabzi", "Palak sabzi", "Mixed veg",
            "Curd", "Raita", "Salad", "Sprouts", "Banana", "Boiled egg", "Guava",
        )
        Cuisine.GENERAL -> listOf(
            "Rice", "Bread", "Pasta", "Oats", "Noodles",
            "Dal", "Chicken curry", "Fish curry", "Paneer curry",
            "Salad", "Mixed veg", "Spinach", "Potato fry",
            "Yogurt", "Boiled egg", "Fruit", "Nuts", "Banana",
        )
    }
}

/**
 * The week's food balance, in plain words: how many planned meals had dal, egg, fish or meat, how many days had
 * vegetables, greens and curd or milk, and how often fruit and millets came up. [light] are the groups to lean
 * towards: greens or vegetables on fewer than 4 of the planned days, fruit fewer than 3 times, or dal, egg and the
 * like at fewer than half the meals. Days with nothing planned don't count against the week.
 */
data class Balance(
    val meals: Int, val protein: Int, val days: Int, val vegDays: Int, val greenDays: Int, val milkDays: Int,
    val fruit: Int, val millet: Int, val light: Set<FoodGroup>,
) {
    val isEmpty: Boolean get() = meals == 0

    companion object {
        fun of(week: List<Map<Slot, Meal>>, dishes: List<Dish>): Balance {
            var meals = 0; var protein = 0; var fruit = 0; var millet = 0
            var days = 0; var veg = 0; var green = 0; var milk = 0
            for (day in week) {
                val planned = day.values.filter { it.kind == Kind.DISH || it.kind == Kind.LEFTOVERS }
                if (planned.isEmpty()) continue
                days++
                val all = HashSet<FoodGroup>()
                for (m in planned) {
                    val g = Food.groupsOf(m, dishes)
                    meals++
                    if (FoodGroup.DAL in g || FoodGroup.EGG in g) protein++
                    if (FoodGroup.FRUIT in g) fruit++
                    if (FoodGroup.MILLET in g) millet++
                    all += g
                }
                if (FoodGroup.VEG in all || FoodGroup.GREEN in all) veg++
                if (FoodGroup.GREEN in all) green++
                if (FoodGroup.MILK in all) milk++
            }
            val light = buildSet {
                if (meals == 0) return@buildSet
                if (green < minOf(4, days)) add(FoodGroup.GREEN)
                if (veg < minOf(4, days)) add(FoodGroup.VEG)
                if (fruit < minOf(3, days)) add(FoodGroup.FRUIT)
                if (protein * 2 < meals) add(FoodGroup.DAL)
            }
            return Balance(meals, protein, days, veg, green, milk, fruit, millet, light)
        }
    }
}
