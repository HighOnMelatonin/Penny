package com.penny

import android.app.Application
import android.content.Context
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.penny.data.EventStore
import com.penny.db.PennyDatabase

class PennyApp : Application() {

    /** The single event store for the whole process (activities and widget share it). */
    val store: EventStore by lazy {
        val driver = AndroidSqliteDriver(PennyDatabase.Schema, this, DB_NAME)
        EventStore(PennyDatabase(driver))
    }

    private companion object {
        const val DB_NAME = "penny.db"
    }
}

val Context.eventStore: EventStore get() = (applicationContext as PennyApp).store
