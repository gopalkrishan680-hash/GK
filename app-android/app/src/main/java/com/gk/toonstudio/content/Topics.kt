package com.gk.toonstudio.content

data class Topic(val id: Int, val category: String, val emoji: String, val title: String)

data class DurationOpt(val label: String, val seconds: Int, val shorts: Boolean)

/**
 * Hazaron topics, kuch base lists ko templates ke saath jod kar.
 * Har topic ka id hamesha same rehta hai, taaki "ban chuka" ka nishan yaad rahe.
 */
object Topics {
    val durations = listOf(
        DurationOpt("30 sec (Short)", 30, true),
        DurationOpt("60 sec (Short)", 60, true),
        DurationOpt("2 min", 120, false),
        DurationOpt("3 min", 180, false),
        DurationOpt("4 min", 240, false),
        DurationOpt("5 min", 300, false),
        DurationOpt("8 min", 480, false),
        DurationOpt("10 min", 600, false),
    )

    private val habits = listOf(
        "Quit Sugar", "Drink 3 Litres of Water Daily", "Quit Smoking", "Sleep Only 4 Hours a Night", "Eat 2 Bananas Daily",
        "Walk 10,000 Steps Daily", "Quit Tea", "Quit Coffee", "Stop Eating Junk Food", "Do Intermittent Fasting",
        "Eat Only Fruits", "Skip Breakfast", "Use Your Phone Before Bed", "Quit Alcohol", "Eat Ghee Daily",
        "Drink Haldi Doodh Daily", "Do Yoga Daily", "Cut Salt in Half", "Eat 3 Eggs Daily", "Drink Cold Drinks Daily",
        "Eat Maggi Every Day", "Do 100 Push-ups Daily", "Take Cold Showers", "Meditate 10 Minutes Daily", "Eat a Handful of Dry Fruits Daily",
        "Chew Every Bite 32 Times", "Drink Coconut Water Daily", "Eat Curd Daily", "Stop Eating Rice", "Eat Raw Garlic Daily",
        "Stop Using Social Media", "Sleep 8 Hours Every Night", "Drink Lemon Water Every Morning", "Eat Only Home Food", "Stop Eating After 7 PM",
        "Sit 10 Hours a Day", "Climb Stairs Instead of Lift", "Eat Sprouts Daily", "Drink Green Tea Daily", "Eat Dark Chocolate Daily",
        "Stop Eating Bread", "Drink Milk Every Night", "Run 5 km Daily", "Eat Papaya Daily", "Drink Jeera Water Daily",
        "Skip Dinner", "Eat Only Raw Vegetables", "Do Surya Namaskar Daily", "Laugh Out Loud Daily", "Wake Up at 5 AM",
        "Stop Eating Fried Food", "Eat Paneer Daily", "Drink Energy Drinks Daily", "Hold Your Pee Too Long", "Skip Brushing at Night",
        "Eat Too Much Chilli", "Drink 1 Litre of Water Before Breakfast", "Eat an Apple a Day", "Stop Eating Wheat", "Eat Soaked Almonds Daily",
        "Play Mobile Games All Night", "Do Pranayama Daily", "Stop Drinking Water from Plastic Bottles", "Eat Only One Meal a Day", "Drink Amla Juice Daily",
        "Use Earphones 8 Hours a Day", "Eat Street Food Daily", "Do Squats Daily", "Drink Ajwain Water Daily", "Eat Watermelon Daily",
        "Stop Eating Biscuits", "Read Books Instead of Scrolling", "Take Afternoon Naps", "Eat Chia Seeds Daily", "Stop Drinking Packaged Juice",
        "Eat Peanuts Daily", "Go Barefoot on Grass Daily", "Do Skipping Rope Daily", "Stop Eating Maida", "Drink Buttermilk Daily",
    )
    private val periods = listOf("7 Days", "21 Days", "30 Days", "90 Days", "1 Year")
    private val habitTemplates = listOf(
        "Your Organs When You %s for %s",
        "What Happens to Your Body If You %s for %s",
        "Organs React: %s for %s",
    )

    private val foods = listOf(
        "Samosa", "Jalebi", "Pani Puri", "Pizza", "Burger", "Maggi", "Biryani", "Chole Bhature", "Momos", "Gulab Jamun",
        "Pakode in Rain", "Vada Pav", "Paneer Butter Masala", "Rajma Chawal", "Dal Khichdi", "Idli Sambar", "Masala Dosa", "Poha", "Paratha with Butter", "Lassi",
        "Cold Coffee", "Energy Drink", "Ice Cream", "French Fries", "Chocolate Cake", "Instant Noodles", "Kachori", "Rasgulla", "Halwa", "Chaat",
        "Banana", "Apple", "Mango", "Papaya", "Pomegranate", "Watermelon", "Orange", "Guava", "Dates", "Almonds",
        "Walnuts", "Peanuts", "Eggs", "Chicken", "Fish", "Ghee", "Honey", "Jaggery", "Turmeric", "Ginger",
        "Garlic", "Green Tea", "Black Coffee", "Milk", "Curd", "Oats", "Brown Rice", "White Rice", "Roti", "Sprouts",
    )
    private val foodTemplates = listOf(
        "Your Organs After Eating %s",
        "What %s Really Does Inside Your Body",
        "Organs Fight Over %s",
    )

    private val events = listOf(
        "You Get a Fever", "You Fall in Love", "You Have an Exam Tomorrow", "You Get Really Angry", "You Eat Too Much at a Wedding",
        "You Skip Lunch", "You Wake Up at 3 AM", "You Catch a Cold", "You Get Food Poisoning", "You Sneeze",
        "You Get a Sunburn", "You Run a Marathon", "You Watch a Horror Movie", "You Get Stuck in Traffic", "You Drink Water After a Long Time",
        "You Eat Spicy Food", "You Cry", "You Laugh Too Hard", "You Get a Paper Cut", "You Hold Your Breath",
        "You Get Vaccinated", "You Have a Hangover", "You Get Stressed at Work", "You Travel to the Mountains", "You Fast for Navratri",
        "You Fast for Ramzan", "You Get Dehydrated in Summer", "You Get Bitten by a Mosquito", "You Smell Your Favourite Food", "You Win a Prize",
        "You Have a Bad Dream", "You Get Jet Lag", "You Eat Too Much Sugar at Diwali", "You Play Holi", "You Stay Awake All Night",
        "You Get a Headache", "You Sit in AC All Day", "You Go Swimming", "You Lift Heavy Weights", "You Get Scared Suddenly",
        "You Burp", "You Hiccup", "You Yawn", "You Get Goosebumps", "Your Foot Falls Asleep",
        "You Eat Ice Cream Too Fast", "You Get Old", "You Turn 18", "You Become a Parent", "You Get Heartbroken",
    )
    private val eventTemplates = listOf("Your Organs When %s", "What Happens Inside Your Body When %s")

    private val diseases = listOf(
        "Diabetes", "High Blood Pressure", "Thyroid", "Fatty Liver", "Kidney Stones", "Acidity", "Migraine", "Asthma", "Dengue", "Malaria",
        "Typhoid", "Anaemia", "PCOD", "Cholesterol", "Constipation", "Gas and Bloating", "Uric Acid", "Arthritis", "Insomnia", "Anxiety",
        "Obesity", "Vitamin D Deficiency", "Vitamin B12 Deficiency", "Cavities", "Hair Fall", "Acne", "Heart Attack", "Stroke", "Jaundice", "Piles",
        "Ulcer", "Allergy", "Sinus", "Back Pain", "Dehydration", "Heat Stroke", "Food Allergy", "Lactose Intolerance", "Iron Deficiency", "Calcium Deficiency",
    )
    private val diseaseTemplates = listOf("%s Explained by Your Organs", "How %s Starts Inside Your Body", "Your Organs vs %s")

    private val myths = listOf(
        "Eating Ghee Makes You Fat", "Cracking Knuckles Causes Arthritis", "You Should Drink 8 Glasses of Water No Matter What",
        "Eating Eggs Is Bad for the Heart", "Sugar Makes Kids Hyper", "Night Bathing Causes Cold", "Eating Fish with Milk Is Dangerous",
        "Detox Juices Clean Your Liver", "Brown Sugar Is Healthy", "You Use Only 10% of Your Brain", "Spicy Food Causes Ulcers",
        "Skipping Meals Helps Weight Loss", "Carbs Are Always Bad", "Sweating Means Burning Fat", "Reading in Dim Light Ruins Eyes",
        "Swallowed Gum Stays for 7 Years", "Cold Weather Gives You Cold", "Fat-Free Food Is Healthy", "More Protein Means More Muscles",
        "Water After Meals Ruins Digestion", "Banana Causes Cough", "Curd at Night Is Harmful", "Mangoes Cause Pimples", "Honey Never Spoils",
        "Late Dinner Makes You Fat", "Lemon Water Burns Fat", "Shaving Makes Hair Grow Thicker", "Sitting Close to TV Hurts Eyes",
        "Eating Carrots Gives Night Vision", "Antibiotics Cure Viral Fever",
    )
    private val mythTemplates = listOf("Organs React to the Myth: \"%s\"", "Myth or Truth? %s")

    private val howItWorks = listOf(
        "How Digestion Works", "Why We Yawn", "Why We Get Hiccups", "How the Heart Pumps Blood", "How Your Kidneys Clean Blood",
        "Why We Sleep", "How Memory Works", "Why We Feel Hungry", "How Your Immune System Fights Germs", "How Lungs Breathe",
        "Why We Sweat", "How Your Liver Handles Medicine", "Why Your Stomach Growls", "How Taste Works", "How Blood Sugar Goes Up and Down",
        "Why Muscles Get Sore", "How Bones Heal", "How Your Body Uses Fat", "How Caffeine Wakes You Up", "Why We Dream",
        "How Your Body Makes Vitamin D", "How a Fever Fights Infection", "Why We Get Brain Freeze", "How Your Body Reacts to Stress", "How the Body Heals a Wound",
        "Where Does Food Go After You Eat", "How Teeth Get Cavities", "How Your Body Controls Temperature", "How Insulin Works", "How Hormones Control Your Mood",
    )
    private val organs = listOf("Brain", "Heart", "Liver", "Stomach", "Kidney", "Lungs", "Teeth", "Intestines", "Pancreas", "Blood Cells")
    private val organTemplates = listOf(
        "A Day in the Life of Your %s", "Your %s's Biggest Complaints", "10 Things Your %s Wants You to Know",
        "What Your %s Does While You Sleep", "Signs Your %s Needs Help", "Best and Worst Foods for Your %s",
    )
    private val debates = listOf(
        "Who Is the Real Boss of the Body?", "Who Works the Hardest?", "Who Suffers Most from Junk Food?", "Who Needs Sleep the Most?",
        "Who Is Most Important?", "Who Gets Blamed for Everything?",
    )
    private val ages = listOf(
        "Your Organs at Age 10 vs 30 vs 60", "Your Body in Your 20s vs 40s", "What Happens to Organs as You Age",
        "Your Organs on Monday Morning vs Sunday", "Your Organs in Summer vs Winter", "Your Organs: Student Life vs Office Life",
        "Your Organs During Exams vs Holidays", "Your Organs in a Village vs a City",
    )

    val all: List<Topic> by lazy { build() }
    val categories: List<String> by lazy { listOf("All") + all.map { it.category }.distinct() }

    private fun build(): List<Topic> {
        val out = ArrayList<Topic>()
        fun add(cat: String, e: String, t: String) { out.add(Topic(t.hashCode(), cat, e, t)) }
        for (h in habits) for (p in periods) for (tpl in habitTemplates) add("Habit Challenge", "📅", tpl.format(h, p))
        for (f in foods) for (tpl in foodTemplates) add("Food", "🍽️", tpl.format(f))
        for (e in events) for (tpl in eventTemplates) add("Body Events", "⚡", tpl.format(e))
        for (d in diseases) for (tpl in diseaseTemplates) add("Health Explained", "🩺", tpl.format(d))
        for (m in myths) for (tpl in mythTemplates) add("Myth Busters", "🧐", tpl.format(m))
        for (x in howItWorks) add("How It Works", "⚙️", x)
        for (o in organs) for (tpl in organTemplates) add("Organ Special", "🫀", tpl.format(o))
        for (d in debates) add("Organ Debates", "🎤", "Organ Debate: $d")
        for (i in organs.indices) for (j in organs.indices) if (i < j) add("Organ Debates", "🥊", "${organs[i]} vs ${organs[j]}: Who Matters More?")
        for (a in ages) add("Life Stages", "⏳", a)
        return out.distinctBy { it.title }
    }
}
