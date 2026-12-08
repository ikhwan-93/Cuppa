package com.cuppa.coffee.ui.settings

/** Why a sign-in or sign-up was refused, with one sentence each. */
enum class AccountError {
    INVALID_EMAIL,
    SHORT_PASSWORD,
    WRONG_PASSWORD,
    UNCONFIRMED,
    DUPLICATE,
    OFFLINE,
    RATE_LIMITED,
    SERVER,
}

sealed interface AccountState {
    data object SignedOut : AccountState
    data object Busy : AccountState
    data class SignedIn(val email: String) : AccountState
    data class ConfirmationSent(val email: String) : AccountState
    data class Refused(val error: AccountError) : AccountState
}
