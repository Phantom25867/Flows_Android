package com.gokhan.goflows.voice

import com.gokhan.goflows.ui.screen.parseMoneyInput
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * İngilizce sesli giriş: Google konuşma tanımanın gerçekte ürettiği biçimdeki cümleler.
 * Tutar, düzenleyicinin kullandığı [parseMoneyInput]'tan geçtikten sonraki değeriyle doğrulanır.
 */
class VoiceExpenseParserEnglishTest {

    private fun parse(text: String) = VoiceExpenseParser.parse(text, "en-US")
    private fun amountOf(text: String) = parse(text).amountText?.let { parseMoneyInput(it) }

    // ---- Tutar ----

    @Test fun `binlik ayiricli tutar`() = assertEquals(1250.0, amountOf("I paid $1,250 for rent")!!, 0.001)
    @Test fun `binlik ve ondalik`() = assertEquals(1250.5, amountOf("spent $1,250.50 on a laptop")!!, 0.001)
    @Test fun `ondalik tutar`() = assertEquals(4.5, amountOf("spent 4.50 on coffee")!!, 0.001)
    @Test fun `dolar ve sent`() = assertEquals(12.5, amountOf("12 dollars and 50 cents for lunch")!!, 0.001)
    @Test fun `marka icindeki sayi tutar sayilmaz`() = assertEquals(99.0, amountOf("Microsoft 365 subscription 99 dollars")!!, 0.001)
    @Test fun `adet degil para birimli sayi`() = assertEquals(20.0, amountOf("3 coffees for $20")!!, 0.001)
    @Test fun `milyon`() = assertEquals(1_200_000.0, amountOf("paid 1,200,000 for the house")!!, 0.001)

    @Test fun `turkce binlik nokta`() =
        assertEquals(1250.0, VoiceExpenseParser.parse("kiraya 1.250 lira ödedim", "tr-TR").amountText?.let { parseMoneyInput(it) }!!, 0.001)

    @Test fun `turkce ondalik virgul`() =
        assertEquals(12.5, VoiceExpenseParser.parse("kahveye 12,50 lira", "tr-TR").amountText?.let { parseMoneyInput(it) }!!, 0.001)

    // ---- Kategori / alt kategori ----

    private fun sub(text: String) = parse(text).subCategoryId

    @Test fun groceries() = assertEquals("exp_dining_groceries", sub("spent 85 dollars on groceries"))
    @Test fun walmart() = assertEquals("exp_dining_groceries", sub("Walmart 64.20"))
    @Test fun coffee() = assertEquals("exp_dining_cafes", sub("Starbucks 6.75"))
    @Test fun dinner() = assertEquals("exp_dining_restaurants", sub("dinner with friends 48 dollars"))
    @Test fun `fine dining restoran`() = assertEquals("exp_dining_restaurants", sub("fine dining 120 dollars"))
    @Test fun `uber eats yemek siparisi`() = assertEquals("exp_dining_online_food", sub("Uber Eats 23"))
    @Test fun `uber taksi`() = assertEquals("exp_transport_taxi_rideshare", sub("Uber ride 18 dollars"))
    @Test fun rent() = assertEquals("exp_housing_rent_mortgage", sub("paid rent 1500"))
    @Test fun `car rental kira degil`() = assertEquals(null, sub("car rental 200 dollars").takeIf { it == "exp_housing_rent_mortgage" })
    @Test fun `gas bill isinma`() = assertEquals("exp_housing_gas_heating", sub("gas bill 75 dollars"))
    @Test fun `gas yakit`() = assertEquals("exp_transport_fuel_ev_charging", sub("filled up gas 45 dollars"))
    @Test fun `su sisesi fatura degil`() = assertEquals(null, sub("bottle of water 2 dollars"))
    @Test fun `water bill`() = assertEquals("exp_housing_water_waste", sub("water bill 40"))
    @Test fun electricity() = assertEquals("exp_housing_electricity", sub("electric bill 110"))
    @Test fun `phone bill`() = assertEquals("exp_housing_mobile_phone", sub("Verizon phone bill 80"))
    @Test fun `portakal suyu telefon degil`() = assertEquals(null, sub("orange juice 4 dollars"))
    @Test fun `metro karti`() = assertEquals("exp_transport_public_transit", sub("metro card 30 dollars"))
    @Test fun `antrenman ulasim degil`() = assertEquals("exp_health_sports_fitness", sub("personal training at the gym 60"))
    @Test fun parking() = assertEquals("exp_transport_parking_tolls", sub("parking 12 dollars"))
    @Test fun `of course egitim degil`() = assertEquals(null, sub("of course I bought it, 15 dollars").takeIf { it == "exp_family_education_courses" })
    @Test fun netflix() = assertEquals("exp_subscriptions_streaming_media", sub("Netflix 15.49"))
    @Test fun pharmacy() = assertEquals("exp_health_pharmacy_medicine", sub("pharmacy 22 dollars"))
    @Test fun walgreens() = assertEquals("exp_health_pharmacy_medicine", sub("Walgreens 18"))
    @Test fun dentist() = assertEquals("exp_health_doctor_dentist", sub("dentist appointment 150"))
    @Test fun gym() = assertEquals("exp_health_sports_fitness", sub("gym membership 40"))
    @Test fun hotel() = assertEquals("exp_lifestyle_flights_lodging", sub("hotel 220 dollars"))
    @Test fun movie() = assertEquals("exp_lifestyle_cinema_concert_events", sub("movie tickets 30"))
    @Test fun `video games`() = assertEquals("exp_lifestyle_hobbies_games", sub("video games 60"))
    @Test fun books() = assertEquals("exp_lifestyle_books_publications", sub("books 25 dollars"))
    @Test fun insurance() = assertEquals("exp_finance_insurance", sub("car insurance 130"))
    @Test fun `vet kopek`() = assertEquals("exp_family_pets_vet", sub("vet for my dog 90"))
    @Test fun haircut() = assertEquals("exp_shopping_hair_salon", sub("haircut 25"))
    @Test fun shoes() = assertEquals("exp_shopping_apparel_footwear", sub("new shoes 80 dollars"))
    @Test fun headphones() = assertEquals("exp_shopping_electronics_software", sub("headphones 199"))
}
