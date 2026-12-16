package com.hoodie.app.data.repo

/**
 * Register and login operations.
 * Owner: Person A.
 *
 * The repository layer hides from the ViewModels where the data comes from
 * (network or local database), so screens only ask for results.
 *
 * TODO: use ApiClient.authApi (register/login) and TokenStore to sign in,
 *  store the returned token, and sign out (clear the token).
 */
class AuthRepository
