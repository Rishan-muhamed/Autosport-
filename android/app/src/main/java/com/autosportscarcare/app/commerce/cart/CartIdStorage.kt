package com.autosportscarcare.app.commerce.cart

import android.content.SharedPreferences

interface CartIdStorage {
    var cartId: String?
}

class SharedPreferencesCartIdStorage(
    private val preferences: SharedPreferences,
    private val key: String = "shopify.cart.id",
) : CartIdStorage {
    override var cartId: String?
        get() = preferences.getString(key, null)
        set(value) {
            preferences.edit().apply {
                if (value == null) remove(key) else putString(key, value)
            }.apply()
        }
}
