@file:Suppress("UNUSED_PARAMETER")
package android.net

class Uri private constructor() { companion object { fun fromParts(scheme: String, part: String, fragment: String?) = Uri(); fun parse(s: String) = Uri() } }
