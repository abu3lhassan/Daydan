package com.abu3lhassan.daydan.settings

/** Small bundled city list for the maghrib time (coordinates rounded to 0.01°). */
data class City(val ar: String, val en: String, val lat: Double, val lon: Double) {
    fun name(arabic: Boolean) = if (arabic) ar else en
    fun saved(arabic: Boolean) = SavedCity(name(arabic), lat, lon)
}

val CITIES = listOf(
    // the Qatif Astronomy Society observatory, so Qatif times match the society's calendar
    City("القطيف", "Qatif", 26.56, 49.94),
    City("سيهات", "Saihat", 26.48, 50.04),
    City("الدمام", "Dammam", 26.43, 50.10),
    City("الخبر", "Khobar", 26.28, 50.21),
    City("الأحساء", "Al-Ahsa", 25.38, 49.59),
    City("الرياض", "Riyadh", 24.71, 46.68),
    City("جدة", "Jeddah", 21.49, 39.19),
    City("مكة المكرمة", "Makkah", 21.42, 39.83),
    City("المدينة المنورة", "Madinah", 24.47, 39.61),
    City("المنامة", "Manama", 26.23, 50.59),
    City("الكويت", "Kuwait City", 29.38, 47.99),
    City("الدوحة", "Doha", 25.29, 51.53),
    City("دبي", "Dubai", 25.20, 55.27),
    City("أبوظبي", "Abu Dhabi", 24.45, 54.38),
    City("مسقط", "Muscat", 23.59, 58.41),
    City("النجف الأشرف", "Najaf", 32.00, 44.34),
    City("كربلاء المقدسة", "Karbala", 32.62, 44.02),
    City("الكاظمية", "Kadhimiya", 33.38, 44.34),
    City("بغداد", "Baghdad", 33.31, 44.37),
    City("البصرة", "Basra", 30.51, 47.78),
    City("سامراء", "Samarra", 34.20, 43.87),
    City("قم المقدسة", "Qom", 34.64, 50.88),
    City("مشهد المقدسة", "Mashhad", 36.30, 59.61),
    City("طهران", "Tehran", 35.69, 51.39),
    City("بيروت", "Beirut", 33.89, 35.50),
    City("دمشق", "Damascus", 33.51, 36.28),
    City("القاهرة", "Cairo", 30.04, 31.24),
    City("إسطنبول", "Istanbul", 41.01, 28.98),
    City("لندن", "London", 51.51, -0.13),
    City("مانشستر", "Manchester", 53.48, -2.24),
    City("باريس", "Paris", 48.86, 2.35),
    City("برلين", "Berlin", 52.52, 13.40),
    City("ستوكهولم", "Stockholm", 59.33, 18.07),
    City("تورنتو", "Toronto", 43.65, -79.38),
    City("ديترويت", "Detroit", 42.33, -83.05),
    City("نيويورك", "New York", 40.71, -74.01),
    City("لوس أنجلوس", "Los Angeles", 34.05, -118.24),
    City("سيدني", "Sydney", -33.87, 151.21),
    City("ملبورن", "Melbourne", -37.81, 144.96),
    City("كراتشي", "Karachi", 24.86, 67.01),
    City("لاهور", "Lahore", 31.55, 74.34),
    City("لكناو", "Lucknow", 26.85, 80.95),
    City("مومباي", "Mumbai", 19.08, 72.88),
    City("باكو", "Baku", 40.41, 49.87),
)
