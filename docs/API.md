# Hoodie API Contract

This document is the contract between the Android client and the Ktor backend. Each side
defines its own DTOs, so field names and behavior must follow this document exactly.
If an endpoint has to change, update this document first and tell the team, then change the code.

- Base URL (from the emulator): `http://10.0.2.2:8080/`
- Body format: JSON (`Content-Type: application/json`). The only exception is photo upload (multipart).
- Authentication: endpoints marked 🔒 require an `Authorization: Bearer <token>` header.
  The token is the `token` field of the register or login response and is valid for 7 days.
  In development it also stops working when the server restarts (unless `JWT_SECRET` is set);
  the app then gets `401` and shows the login screen, so the user just logs in again.

## General rules

| Topic | Rule |
|-------|------|
| Field names | camelCase: `displayName`, `placeId`. Database names such as `display_name` are mapped to this form in JSON. |
| IDs | Integers (`Long` in Kotlin). |
| Coordinates | Decimal numbers (`Double`), WGS84. `latitude` -90…90, `longitude` -180…180. |
| Timestamps | ISO-8601 in UTC, as text: `"2026-12-16T10:00:00Z"`. |
| Missing values | An optional field without a value is not left out; it is sent as `null`. |
| Unknown fields | Both sides ignore fields they do not know (`ignoreUnknownKeys = true`). |
| Photo URLs | Relative paths: `"/uploads/3f2a9c.jpg"`. Android joins them with `API_BASE_URL`. |
| Categories | Places: `cafe`, `workspace`, `restaurant`, `park`, `museum`, `school`, `other`. Events: `concert`, `exhibition`. Any other value returns `400`. |
| Opening hours | Local time as `"HH:mm"`, the same every day: `"08:00"`. |

## Errors

Every failed request returns a suitable status code and this body:

```json
{ "error": "Rating must be between 1 and 5" }
```

`error` is a short English message for developers. The app does not show it to the user;
it picks a Turkish message from `strings.xml` based on the status code.

| Code | When |
|------|------|
| `400 Bad Request` | The body cannot be read, a required field is missing, or a value is invalid (e.g. rating outside 1–5, unknown category) |
| `401 Unauthorized` | A 🔒 endpoint was called without a token, or the token is invalid or expired; wrong e-mail or password at login |
| `403 Forbidden` | The place belongs to another user, so it cannot be changed or deleted |
| `404 Not Found` | The requested place does not exist (for `GET /auth/me`: the token's user no longer exists) |
| `409 Conflict` | The e-mail is already registered |
| `500 Internal Server Error` | Unexpected server error (`{"error": "Internal server error"}`) |

When a 🔒 request returns `401`, Android deletes the stored token and goes back to the login screen.

## Health

### GET /health
Returns `200` and the plain text `ok` (not JSON) when the server is up.

## Authentication

Shared response model **AuthResponse**:

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "user": { "id": 1, "email": "ali@example.com", "displayName": "Ali" }
}
```

### POST /auth/register
Creates a new user and signs them in right away.

Request:
```json
{ "email": "Ali@Example.com", "password": "secret123", "displayName": "Ali" }
```

- `email`: must contain `@`. The server trims spaces and lowercases it; the response contains the lowercase form.
- `password`: at least 6 characters. Only its BCrypt hash is stored.
- `displayName`: 1–100 characters.

Response `201 Created`: AuthResponse.

Errors: `400` missing or invalid field · `409` e-mail already registered.

### POST /auth/login
Request:
```json
{ "email": "ali@example.com", "password": "secret123" }
```

The e-mail is trimmed and lowercased before the lookup, the same way as at registration.

Response `200 OK`: AuthResponse.

Errors: `400` missing field · `401` wrong e-mail or password (the response does not say which one).

### GET /auth/me 🔒
Returns the signed-in user. The app calls it at startup when a token is stored, to check
that the token is still accepted; a `401` sends the user back to the login screen.

Response `200 OK`: the `user` object of AuthResponse.

```json
{ "id": 1, "email": "ali@example.com", "displayName": "Ali" }
```

Errors: `401` missing, invalid or expired token · `404` the token's user no longer exists.

## Places

Model used in lists, **PlaceDto**:

```json
{
  "id": 3,
  "name": "Moda Kahve",
  "category": "cafe",
  "latitude": 40.9862,
  "longitude": 29.0253,
  "address": "Moda Cd. 12, Kadıköy",
  "averageRating": 4.5,
  "reviewCount": 2,
  "coverPhotoUrl": "/uploads/3f2a9c.jpg",
  "distanceMeters": 320,
  "opensAt": "08:00",
  "closesAt": "23:00",
  "startsAt": null,
  "endsAt": null
}
```

| Field | Type | Note |
|-------|------|------|
| `address` | text or `null` | |
| `averageRating` | decimal or `null` | `null` when the place has no reviews. Rounded to one decimal place. |
| `reviewCount` | integer | |
| `coverPhotoUrl` | text or `null` | The place's first uploaded photo; `null` when it has no photos. |
| `distanceMeters` | integer or `null` | Distance from the requested location, rounded to meters. `null` in lists without a location (favorites, own places). |
| `opensAt`, `closesAt` | `"HH:mm"` or `null` | Opening hours, see below. |
| `startsAt`, `endsAt` | timestamp or `null` | Start and end of an event, see below. |

### Opening hours and event dates

A category is either a place or an event, and each kind has its own pair of fields. The fields
of the other kind must be `null`; sending them returns `400`.

- **Places** may have opening hours: both `opensAt` and `closesAt`, or neither. A closing time
  before the opening time belongs to the next day (`11:00`–`01:00`). Equal times mean that the
  place is always open.
- **Events** (`concert`, `exhibition`) must have `startsAt`; `endsAt` is optional and must be later.
  An event is over after `endsAt`, or 12 hours after `startsAt` when it has no end. Events that
  are over are left out of `GET /places`, but still returned everywhere else (details, favorites,
  own places).

### GET /places?lat&lon&radius&category&q
Returns the places around the given location, nearest first.

| Parameter | Required | Description |
|-----------|----------|-------------|
| `lat`, `lon` | yes | Center of the search. Missing or out of range returns `400`. |
| `radius` | no | In meters. Default `2000`; values above `20000` are treated as `20000`. |
| `category` | no | One of the categories; when given, only that category is returned. |
| `q` | no | Case-insensitive text search in the name or description. |

Example: `GET /places?lat=40.99&lon=29.03&radius=1500&category=cafe&q=coffee`

Response `200 OK`: array of `PlaceDto`, at most 100 items. An empty array `[]` when nothing matches.

Errors: `400` missing or invalid parameter.

### GET /places/mine 🔒
The places and events the signed-in user has added, newest first.

Response `200 OK`: array of `PlaceDto` with `distanceMeters` `null`. An empty array `[]` when there are none.

Errors: `401`.

### GET /places/{id}
Details of one place. Model **PlaceDetailDto**:

```json
{
  "id": 3,
  "name": "Moda Kahve",
  "description": "A small coffee shop with a sea view.",
  "category": "cafe",
  "latitude": 40.9862,
  "longitude": 29.0253,
  "address": "Moda Cd. 12, Kadıköy",
  "opensAt": "08:00",
  "closesAt": "23:00",
  "startsAt": null,
  "endsAt": null,
  "createdBy": { "id": 1, "displayName": "Ali" },
  "createdAt": "2026-12-10T14:22:05Z",
  "averageRating": 4.5,
  "reviewCount": 2,
  "photos": [
    { "id": 7, "url": "/uploads/3f2a9c.jpg" }
  ],
  "reviews": [
    {
      "id": 12,
      "rating": 5,
      "comment": "Great coffee.",
      "author": { "id": 2, "displayName": "Ayşe" },
      "createdAt": "2026-12-12T09:01:44Z"
    }
  ]
}
```

- `description`: text or `null`.
- `photos`: in upload order (the first one is the cover photo).
- `reviews`: newest first. A review's `comment` may be `null` (rating only).
- Whether the place is a favorite is not returned here; Android reads it from the favorites in Room.

Errors: `400` `id` is not a number · `404` place not found.

### POST /places 🔒
Adds a new place. The creator is taken from the token.

Request:
```json
{
  "name": "Moda Kahve",
  "description": "A small coffee shop with a sea view.",
  "category": "cafe",
  "latitude": 40.9862,
  "longitude": 29.0253,
  "address": "Moda Cd. 12, Kadıköy",
  "opensAt": "08:00",
  "closesAt": "23:00",
  "startsAt": null,
  "endsAt": null
}
```

- `name`: 1–200 characters. `address`: at most 300 characters.
- `description` and `address` are optional (may be `null`).
- `opensAt`, `closesAt`, `startsAt`, `endsAt`: see "Opening hours and event dates".

Response `201 Created`: the new place's PlaceDetailDto (`photos` and `reviews` are empty arrays,
`averageRating` is `null`). Photos are uploaded afterwards, using the returned `id`.

Errors: `400` missing or invalid field · `401`.

### PUT /places/{id} 🔒
Changes a place. Only the user who added it may do this. The request is the same as for
`POST /places` and replaces all of its fields: a field that is left out or `null` is cleared.
Photos and reviews are not affected.

Response `200 OK`: the changed place's PlaceDetailDto.

Errors: `400` missing or invalid field · `401` · `403` added by another user · `404` place not found.

### DELETE /places/{id} 🔒
Deletes a place with its photos and reviews, and removes it from everyone's favorites. Only the
user who added it may do this.

Response `204 No Content`.

Errors: `400` `id` is not a number · `401` · `403` added by another user · `404` place not found.

### POST /places/{id}/photos 🔒
Uploads one photo for a place. The body is `multipart/form-data`; the file is sent in a part
named `photo`. One file per request. Any signed-in user can add photos to any place.

- Accepted types: JPEG, PNG, WebP. At most 5 MB.
- The server saves the file under `uploads/` with a unique name.

Response `201 Created`: **PhotoDto**

```json
{ "id": 7, "url": "/uploads/3f2a9c.jpg" }
```

Errors: `400` no file, unsupported type or larger than 5 MB · `401` · `404` place not found.

## Reviews

### POST /places/{id}/reviews 🔒
Adds a review with a rating to a place. The author is taken from the token. The same user may
write more than one review for a place.

Request:
```json
{ "rating": 5, "comment": "Great coffee." }
```

- `rating`: integer from 1 to 5.
- `comment`: optional (may be `null`), at most 1000 characters.

Response `201 Created`: **ReviewDto** (same shape as the items of `reviews` in GET /places/{id}).

Errors: `400` rating out of range or comment too long · `401` · `404` place not found.

## Favorites

### GET /favorites 🔒
The signed-in user's favorite places, most recently added first.

Response `200 OK`: array of `PlaceDto`. Since no location is given, `distanceMeters` is `null`
in every item. An empty array `[]` when there are no favorites.

Errors: `401`.

### POST /favorites 🔒
Adds a place to favorites.

Request:
```json
{ "placeId": 3 }
```

Response `204 No Content` (no body). Also `204` when the place is already a favorite; this is not an error.

Errors: `400` `placeId` missing · `401` · `404` place not found.

### DELETE /favorites/{placeId} 🔒
Removes a place from favorites. No request body.

Response `204 No Content`. Also `204` when the place was not a favorite.

Errors: `400` `placeId` is not a number · `401`.
