# Role B and Role C integration test

This test was performed on the combined implementation at `8a784bc` with
the Role B creation-response model aligned to the shared `PlaceDetailDto`.

## Environment

- Android API 36 emulator and the actual Ktor backend.
- Disposable PostgreSQL 16 database initialized with the development seed.
- Generated PNG fixtures; the shared development database was not modified.

## Results

| Scenario | Result |
| --- | --- |
| Compare the POST /places response with GET /places/{id} immediately after creation | Passed; identical JSON, including nullable fields and empty collections |
| Check invalid/unauthenticated creation, invalid detail ID and missing place | Passed; expected 400, 401 and 404 responses |
| Submit an empty Add Place form and choose a map location | Passed |
| Create a place with a corrupt PNG and retry with the valid fixture | Passed; the place ID remained the same |
| Match the uploaded file to the nearby list and detail response | Passed; downloaded bytes matched the fixture |
| Open the new marker on Explore | Passed; correct detail name, category, description, address and displayed cover |
| Write a review in the detail screen | Passed; both nearby and detail APIs reported one review with an average of 4.0 |
| Add the place to favorites, open it from Saved Places, then remove it | Passed; consistent metadata, rendered cover and server/list removal |
| Add a rating-only review from another account | Passed; both nearby and detail APIs reported two reviews with an average of 2.5 |
| Upload a second PNG | Passed; detail listed both photos in upload order, and nearby and favorites retained the first cover |
| Search by category and description | Passed; matching searches included the new place and the wrong category excluded it |
| Refresh Explore and reopen the marker | Passed; detail displayed the updated rating and original cover |
| Create a second place without a photo and open its marker | Passed; optional fields and photo were absent, and reviews and rating were empty |
| Backend build, Android debug build and lint | Passed; lint reported zero errors and ten existing warnings |

The database contained exactly the three expected test places (one API
contract fixture and two Android-created fixtures). The photo-bearing place
had two photos, two reviews and no remaining test favorites. The other
places had no photos or reviews.

The generated files and disposable database were removed and the emulator
test account was signed out. No Role C implementation files or API contract
fields needed changes.
