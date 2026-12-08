package com.concertx.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room entity representing a concert event in the `Concerts` table.
 */
@Entity(tableName = "Concerts")
data class ConcertEntity(
    @PrimaryKey
    @ColumnInfo(name = "ConcertID")
    val concertId: Int,
    @ColumnInfo(name = "Title")
    val title: String,
    @ColumnInfo(name = "Artist")
    val artist: String,
    @ColumnInfo(name = "Venue")
    val venue: String,
    @ColumnInfo(name = "City")
    val city: String,
    @ColumnInfo(name = "Latitude")
    val latitude: Double,
    @ColumnInfo(name = "Longitude")
    val longitude: Double,
    @ColumnInfo(name = "Date")
    val date: String,
    @ColumnInfo(name = "Price")
    val price: Int,
    @ColumnInfo(name = "Image")
    val image: String,
    @ColumnInfo(name = "Description")
    val description: String,
    @ColumnInfo(name = "Stock")
    val stock: Int
)
