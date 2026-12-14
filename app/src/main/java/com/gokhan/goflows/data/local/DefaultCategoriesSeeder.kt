package com.gokhan.goflows.data.local

import com.gokhan.goflows.data.local.dao.CategoryDao
import com.gokhan.goflows.data.local.entity.CategoryEntity
import com.gokhan.goflows.data.local.entity.SubCategoryEntity
import com.gokhan.goflows.data.model.TransactionType

object DefaultCategoriesSeeder {
    private data class CategorySeed(
        val id: String,
        val type: TransactionType,
        val icon: String,
        val color: String,
        val subCategories: List<Pair<String, String>>
    )

    private val seeds = listOf(
        CategorySeed("exp_dining", TransactionType.EXPENSE, "restaurant", "#D97A66", listOf(
            "groceries" to "shopping_cart", "restaurants" to "restaurant", "cafes" to "coffee",
            "online_food" to "delivery_dining", "nightlife" to "nightlife", "other" to "more_horiz"
        )),
        CategorySeed("exp_housing", TransactionType.EXPENSE, "home", "#9B87C5", listOf(
            "rent_mortgage" to "home", "dues" to "apartment", "electricity" to "bolt",
            "gas_heating" to "local_fire_department", "water_waste" to "water_drop",
            "internet_tv" to "wifi", "mobile_phone" to "smartphone", "renovation_furniture" to "chair", "home_services" to "cleaning_services", "other" to "more_horiz"
        )),
        CategorySeed("exp_transport", TransactionType.EXPENSE, "directions_car", "#D99A48", listOf(
            "fuel_ev_charging" to "local_gas_station", "public_transit" to "directions_bus",
            "taxi_rideshare" to "local_taxi", "parking_tolls" to "local_parking",
            "maintenance_repair" to "build", "insurance_registration" to "verified_user",
            "loan_leasing" to "car_rental", "other" to "more_horiz"
        )),
        CategorySeed("exp_shopping", TransactionType.EXPENSE, "shopping_bag", "#C77F54", listOf(
            "apparel_footwear" to "checkroom", "electronics_software" to "devices",
            "cosmetics_personal_care" to "face", "hair_salon" to "content_cut", "other" to "more_horiz"
        )),
        CategorySeed("exp_subscriptions", TransactionType.EXPENSE, "subscriptions", "#8674B8", listOf(
            "streaming_media" to "live_tv", "cloud_productivity" to "cloud",
            "memberships" to "card_membership", "other" to "more_horiz"
        )),
        CategorySeed("exp_health", TransactionType.EXPENSE, "health_and_safety", "#C86F72", listOf(
            "pharmacy_medicine" to "medication", "doctor_dentist" to "medical_services",
            "sports_fitness" to "fitness_center", "eyewear_medical_devices" to "visibility", "other" to "more_horiz"
        )),
        CategorySeed("exp_lifestyle", TransactionType.EXPENSE, "celebration", "#A17CB7", listOf(
            "flights_lodging" to "flight", "cinema_concert_events" to "confirmation_number",
            "hobbies_games" to "sports_esports", "books_publications" to "menu_book", "other" to "more_horiz"
        )),
        CategorySeed("exp_finance", TransactionType.EXPENSE, "account_balance", "#71869B", listOf(
            "taxes_fees" to "request_quote", "debt_loan_payments" to "payments",
            "bank_fees_interest" to "account_balance_wallet", "insurance" to "security",
            "investments_savings" to "savings", "other" to "more_horiz"
        )),
        CategorySeed("exp_family", TransactionType.EXPENSE, "family_restroom", "#C27B8B", listOf(
            "education_courses" to "school", "child_care" to "child_care",
            "pets_vet" to "pets", "gifts_donations" to "card_giftcard", "child_support" to "diversity_3", "other" to "more_horiz"
        )),
        CategorySeed("inc_salary", TransactionType.INCOME, "account_balance_wallet", "#4F9C78", listOf(
            "primary_salary" to "payments", "bonus_commission" to "redeem", "overtime" to "schedule", "other" to "more_horiz"
        )),
        CategorySeed("inc_business", TransactionType.INCOME, "work", "#5A9A9A", listOf(
            "freelance" to "laptop", "sales_trade" to "storefront", "customer_collections" to "receipt_long", "other" to "more_horiz"
        )),
        CategorySeed("inc_investments", TransactionType.INCOME, "trending_up", "#719B68", listOf(
            "dividends" to "paid", "interest_returns" to "percent", "trading_profit" to "candlestick_chart", "other" to "more_horiz"
        )),
        CategorySeed("inc_rental", TransactionType.INCOME, "key", "#9B8B62", listOf(
            "residential" to "home", "commercial_other" to "business", "other" to "more_horiz"
        )),
        CategorySeed("inc_digital", TransactionType.INCOME, "devices", "#6386A1", listOf(
            "apps_software" to "apps", "content_royalties" to "copyright",
            "products" to "inventory_2", "other" to "more_horiz"
        )),
        CategorySeed("inc_benefits", TransactionType.INCOME, "volunteer_activism", "#9A718F", listOf(
            "government_support" to "account_balance", "pension_insurance" to "elderly",
            "scholarships_education" to "school", "child_support" to "diversity_3", "other" to "more_horiz"
        )),
        CategorySeed("exp_general", TransactionType.EXPENSE, "more_horiz", "#84918D", listOf(
            "uncategorized" to "more_horiz"
        )),
        CategorySeed("inc_other", TransactionType.INCOME, "more_horiz", "#84918D", listOf(
            "gifts_allowance" to "card_giftcard", "refunds_reimbursements" to "currency_exchange",
            "miscellaneous" to "attach_money"
        )),
        // Transferler için gizli kategori: gelir/gider listelerinde görünmez, yalnızca yabancı anahtar içindir.
        CategorySeed("transfer", TransactionType.TRANSFER, "swap_horiz", "#5B8DEF", emptyList())
    )

    suspend fun seed(categoryDao: CategoryDao) {
        categoryDao.upsertCategories(
            seeds.mapIndexed { index, seed ->
                CategoryEntity(
                    id = seed.id,
                    type = seed.type,
                    nameKey = seed.id,
                    iconName = seed.icon,
                    colorHex = seed.color,
                    sortOrder = index
                )
            }
        )
        categoryDao.insertSubCategories(
            seeds.flatMap { seed ->
                seed.subCategories.mapIndexed { index, subCategory ->
                    val id = "${seed.id}_${subCategory.first}"
                    SubCategoryEntity(
                        id = id,
                        parentCategoryId = seed.id,
                        nameKey = id,
                        iconName = subCategory.second,
                        sortOrder = index
                    )
                }
            }
        )
    }
}
