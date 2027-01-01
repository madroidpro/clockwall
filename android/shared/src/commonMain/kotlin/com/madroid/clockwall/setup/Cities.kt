package com.madroid.clockwall.setup

import com.madroid.clockwall.model.Location

/**
 * A built-in list of cities, so a location can be found without a geocoding service: ClockWall talks
 * only to Google Calendar and Open-Meteo. The setup page (android/setup-qr/index.html) carries the same
 * list; CitiesTest checks the two match. For anywhere else, type the latitude and longitude.
 */
object Cities {
    data class City(val name: String, val region: String, val latitude: Double, val longitude: Double) {
        val label: String get() = "$name, $region"
        fun toLocation() = Location(latitude, longitude, name)
    }

    val ALL: List<City> = listOf(
        // India
        City("Agra", "India", 27.1767, 78.0081),
        City("Ahmedabad", "India", 23.0225, 72.5714),
        City("Amritsar", "India", 31.634, 74.8723),
        City("Bengaluru", "India", 12.9716, 77.5946),
        City("Bhopal", "India", 23.2599, 77.4126),
        City("Bhubaneswar", "India", 20.2961, 85.8245),
        City("Chandigarh", "India", 30.7333, 76.7794),
        City("Chennai", "India", 13.0827, 80.2707),
        City("Coimbatore", "India", 11.0168, 76.9558),
        City("Dehradun", "India", 30.3165, 78.0322),
        City("Delhi", "India", 28.6139, 77.209),
        City("Goa (Panaji)", "India", 15.4909, 73.8278),
        City("Guwahati", "India", 26.1445, 91.7362),
        City("Hyderabad", "India", 17.385, 78.4867),
        City("Indore", "India", 22.7196, 75.8577),
        City("Jaipur", "India", 26.9124, 75.7873),
        City("Kochi", "India", 9.9312, 76.2673),
        City("Kolkata", "India", 22.5726, 88.3639),
        City("Lucknow", "India", 26.8467, 80.9462),
        City("Madurai", "India", 9.9252, 78.1198),
        City("Mangaluru", "India", 12.9141, 74.856),
        City("Mumbai", "India", 19.076, 72.8777),
        City("Mysuru", "India", 12.2958, 76.6394),
        City("Nagpur", "India", 21.1458, 79.0882),
        City("Patna", "India", 25.5941, 85.1376),
        City("Puducherry", "India", 11.9416, 79.8083),
        City("Pune", "India", 18.5204, 73.8567),
        City("Surat", "India", 21.1702, 72.8311),
        City("Thiruvananthapuram", "India", 8.5241, 76.9366),
        City("Vadodara", "India", 22.3072, 73.1812),
        City("Varanasi", "India", 25.3176, 82.9739),
        City("Visakhapatnam", "India", 17.6868, 83.2185),
        // Nearby
        City("Colombo", "Sri Lanka", 6.9271, 79.8612),
        City("Dhaka", "Bangladesh", 23.8103, 90.4125),
        City("Kathmandu", "Nepal", 27.7172, 85.324),
        City("Karachi", "Pakistan", 24.8607, 67.0011),
        City("Dubai", "United Arab Emirates", 25.2048, 55.2708),
        City("Abu Dhabi", "United Arab Emirates", 24.4539, 54.3773),
        City("Doha", "Qatar", 25.2854, 51.531),
        City("Muscat", "Oman", 23.588, 58.3829),
        City("Riyadh", "Saudi Arabia", 24.7136, 46.6753),
        City("Singapore", "Singapore", 1.3521, 103.8198),
        City("Kuala Lumpur", "Malaysia", 3.139, 101.6869),
        City("Bangkok", "Thailand", 13.7563, 100.5018),
        City("Jakarta", "Indonesia", -6.2088, 106.8456),
        City("Manila", "Philippines", 14.5995, 120.9842),
        City("Hong Kong", "China", 22.3193, 114.1694),
        City("Shanghai", "China", 31.2304, 121.4737),
        City("Beijing", "China", 39.9042, 116.4074),
        City("Seoul", "South Korea", 37.5665, 126.978),
        City("Tokyo", "Japan", 35.6762, 139.6503),
        // Elsewhere
        City("Sydney", "Australia", -33.8688, 151.2093),
        City("Melbourne", "Australia", -37.8136, 144.9631),
        City("Perth", "Australia", -31.9505, 115.8605),
        City("Auckland", "New Zealand", -36.8485, 174.7633),
        City("Nairobi", "Kenya", -1.2921, 36.8219),
        City("Johannesburg", "South Africa", -26.2041, 28.0473),
        City("Cape Town", "South Africa", -33.9249, 18.4241),
        City("Cairo", "Egypt", 30.0444, 31.2357),
        City("Lagos", "Nigeria", 6.5244, 3.3792),
        City("Istanbul", "Turkey", 41.0082, 28.9784),
        City("Moscow", "Russia", 55.7558, 37.6173),
        City("London", "United Kingdom", 51.5074, -0.1278),
        City("Manchester", "United Kingdom", 53.4808, -2.2426),
        City("Edinburgh", "United Kingdom", 55.9533, -3.1883),
        City("Dublin", "Ireland", 53.3498, -6.2603),
        City("Paris", "France", 48.8566, 2.3522),
        City("Amsterdam", "Netherlands", 52.3676, 4.9041),
        City("Brussels", "Belgium", 50.8503, 4.3517),
        City("Berlin", "Germany", 52.52, 13.405),
        City("Munich", "Germany", 48.1351, 11.582),
        City("Frankfurt", "Germany", 50.1109, 8.6821),
        City("Zurich", "Switzerland", 47.3769, 8.5417),
        City("Vienna", "Austria", 48.2082, 16.3738),
        City("Stockholm", "Sweden", 59.3293, 18.0686),
        City("Oslo", "Norway", 59.9139, 10.7522),
        City("Copenhagen", "Denmark", 55.6761, 12.5683),
        City("Helsinki", "Finland", 60.1699, 24.9384),
        City("Madrid", "Spain", 40.4168, -3.7038),
        City("Barcelona", "Spain", 41.3874, 2.1686),
        City("Lisbon", "Portugal", 38.7223, -9.1393),
        City("Rome", "Italy", 41.9028, 12.4964),
        City("Milan", "Italy", 45.4642, 9.19),
        City("Athens", "Greece", 37.9838, 23.7275),
        City("Warsaw", "Poland", 52.2297, 21.0122),
        City("New York", "United States", 40.7128, -74.006),
        City("Boston", "United States", 42.3601, -71.0589),
        City("Washington", "United States", 38.9072, -77.0369),
        City("Chicago", "United States", 41.8781, -87.6298),
        City("Atlanta", "United States", 33.749, -84.388),
        City("Miami", "United States", 25.7617, -80.1918),
        City("Dallas", "United States", 32.7767, -96.797),
        City("Houston", "United States", 29.7604, -95.3698),
        City("Denver", "United States", 39.7392, -104.9903),
        City("Phoenix", "United States", 33.4484, -112.074),
        City("Los Angeles", "United States", 34.0522, -118.2437),
        City("San Francisco", "United States", 37.7749, -122.4194),
        City("San Jose", "United States", 37.3382, -121.8863),
        City("Seattle", "United States", 47.6062, -122.3321),
        City("Toronto", "Canada", 43.6532, -79.3832),
        City("Vancouver", "Canada", 49.2827, -123.1207),
        City("Montreal", "Canada", 45.5017, -73.5673),
        City("Mexico City", "Mexico", 19.4326, -99.1332),
        City("São Paulo", "Brazil", -23.5505, -46.6333),
        City("Rio de Janeiro", "Brazil", -22.9068, -43.1729),
        City("Buenos Aires", "Argentina", -34.6037, -58.3816),
        City("Santiago", "Chile", -33.4489, -70.6693),
        City("Lima", "Peru", -12.0464, -77.0428),
        City("Bogotá", "Colombia", 4.711, -74.0721),
    )

    /** Folds case and accents, so "sao" finds "São Paulo" and "bogota" finds "Bogotá". */
    fun fold(s: String): String = buildString {
        for (c in s.lowercase()) append(
            when (c) {
                'á', 'à', 'â', 'ä', 'ã', 'å' -> 'a'
                'é', 'è', 'ê', 'ë' -> 'e'
                'í', 'ì', 'î', 'ï' -> 'i'
                'ó', 'ò', 'ô', 'ö', 'õ' -> 'o'
                'ú', 'ù', 'û', 'ü' -> 'u'
                'ç' -> 'c'
                'ñ' -> 'n'
                else -> c
            },
        )
    }

    /**
     * Cities whose name (or country) matches what's typed: names starting with it first, then names
     * containing it, then country matches. The setup page's search does the same.
     */
    fun search(query: String, max: Int = 8): List<City> {
        val q = fold(query.trim())
        if (q.isEmpty()) return emptyList()
        val starts = ALL.filter { fold(it.name).startsWith(q) }
        val contains = ALL.filter { it !in starts && fold(it.name).contains(q) }
        val region = ALL.filter { it !in starts && it !in contains && fold(it.region).startsWith(q) }
        return (starts + contains + region).take(max)
    }
}
