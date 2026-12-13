# Local API

Base URL is `http://127.0.0.1:8080/api/v1`. JSON POST requests must set `Content-Type: application/json` and `X-Aero: 1`. Send the session cookie returned by registration or login. No real card or identity data is required.

| Method | Path | Access and behavior |
| --- | --- | --- |
| GET | /system/status | Public application status |
| GET | /airports | City, IATA code and zone |
| GET | /flights?from=DEL&to=BOM&date=YYYY-MM-DD | Public search by departure date at origin |
| GET | /flights/{id} | One flight and occupied seats |
| POST | /register | name, email and password. Opens a customer session |
| POST | /login | email and password. Opens a session |
| GET | /me | Signed-in identity |
| POST | /logout | Invalidate current cookie |
| POST | /bookings | Create or replay a temporary hold |
| GET | /bookings | Current customer’s history |
| GET | /bookings/{pnr} | Owner only. Includes tickets, payments and events |
| POST | /bookings/{pnr}/decline | Simulated refusal. No charge |
| POST | /bookings/{pnr}/pay | Simulated capture. Replays return the existing confirmation |
| POST | /bookings/{pnr}/checkin | Check in all eligible segments |
| GET | /bookings/{pnr}/qr/{code} | Owner only. SVG for checked-in, confirmed tickets |
| POST | /bookings/{pnr}/cancel | Release all legs and refund a confirmed booking |
| GET | /ops | Admin metrics, routes and recent activity |
| POST | /ops/flights | Schedule a new dated flight |
| POST | /ops/{id}/delay | Add 30 minutes. Every request adds another delay |
| POST | /ops/{id}/cancel | Cancel the flight and its active bookings |

## PowerShell demonstration

Run against a local instance. This creates a disposable demo account and confirms a fictional trip. The script selects an unoccupied economy seat from a Delhi to Mumbai flight. The script assumes an Indian system date.

```powershell
$base = 'http://127.0.0.1:8080/api/v1'
$headers = @{ 'X-Aero' = '1' }
$account = @{ name = 'Test Guest'; email = "$([guid]::NewGuid())@example.test"; password = [guid]::NewGuid().ToString() }
Invoke-RestMethod "$base/register" -Method Post -Headers $headers -Body ($account | ConvertTo-Json) -ContentType 'application/json' -SessionVariable web
$day = (Get-Date).AddDays(1).ToString('yyyy-MM-dd')
$flights = Invoke-RestMethod "$base/flights?from=DEL&to=BOM&date=$day"
$f = $flights[0]
$seat = 3..8 | ForEach-Object { "$($_)A" } | Where-Object { $_ -notin $f.taken } | Select-Object -First 1
if (-not $seat) { throw 'Select a different flight or seat column.' }
$request = @{
    key = [guid]::NewGuid().ToString()
    flights = @($f.id)
    passengers = @(@{ name = 'Test Guest'; bags = 0; seats = @($seat) })
    promo = ''
    expected = $f.fare
}
$hold = Invoke-RestMethod "$base/bookings" -Method Post -WebSession $web -Headers $headers -Body ($request | ConvertTo-Json -Depth 6) -ContentType 'application/json'
Invoke-RestMethod "$base/bookings/$($hold.pnr)/pay" -Method Post -WebSession $web -Headers $headers -Body '{}' -ContentType 'application/json'
```

For return trips, send two flight IDs in journey order and two seat codes per passenger in the same order. Use a unique key of 12–60 letters, digits or hyphens. Retry the identical hold with its original key after a transport failure. Change the key when changing the itinerary. Read the returned state before paying.

To schedule a departure as an administrator, send number, origin, destination, departure (ISO local date-time without offset), minutes, fare and gate. Flight numbers for added services must match AN plus four digits. The authenticated operator can also book their own demo trips.

Validation errors return HTTP 400, missing sessions 401, unauthorized roles 403, missing or unowned bookings 404 and inventory or lifecycle conflicts 409. Domain errors include a ProblemDetail detail field. On a stale fare or seat conflict, reload current availability and confirm the revised price.
