package com.hoodie.app.data.repo

/**
 * Listing, detail, creating places, uploading photos and posting reviews.
 * Owners: Person B (list, create, photos) and Person C (detail, reviews, added after B's first push).
 *
 * The repository layer hides from the ViewModels where the data comes from
 * (network or local database), so screens only ask for results.
 *
 * TODO: use ApiClient.placeApi to fetch nearby places, create a place, upload a photo,
 *  load a place's detail and post a review with a rating.
 */
class PlaceRepository
