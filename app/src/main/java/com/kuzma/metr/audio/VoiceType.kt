package com.kuzma.metr.audio

enum class VoiceType {
    AUTO,
    MALE,
    FEMALE,
    ;

    companion object {
        fun fromStorage(value: String?): VoiceType = entries.firstOrNull {
            it.name.equals(value, ignoreCase = true)
        } ?: AUTO
    }
}
