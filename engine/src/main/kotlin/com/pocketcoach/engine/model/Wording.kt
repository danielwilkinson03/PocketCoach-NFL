package com.pocketcoach.engine.model

/** A name as an owner: "Buffalo's", "LA Rams'". */
fun owned(name: String): String = if (name.endsWith("s")) "$name'" else "$name's"
