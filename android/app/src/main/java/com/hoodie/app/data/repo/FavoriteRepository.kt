package com.hoodie.app.data.repo

/**
 * Favorite operations: writes both to the backend and to the local Room database.
 * Owner: Person C.
 *
 * The repository layer hides from the ViewModels where the data comes from
 * (network or local database), so screens only ask for results.
 *
 * TODO: send add/remove to ApiClient.favoriteApi and mirror the change with FavoriteDao;
 *  read the list from Room so the saved places screen also works offline.
 */
class FavoriteRepository
