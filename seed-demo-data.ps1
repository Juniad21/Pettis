# Seeds demo users, pets and scans through the running Pettis backend.
# Usage (backend must be running):  powershell -ExecutionPolicy Bypass -File scripts\seed-demo-data.ps1
$api = "http://localhost:8080"
$password = "Pettis123"

function Post($path, $body, $token) {
    $headers = @{}
    if ($token) { $headers["Authorization"] = "Bearer $token" }
    Invoke-RestMethod -Method Post -Uri "$api$path" -Headers $headers `
        -ContentType "application/json" -Body ($body | ConvertTo-Json)
}

function GetToken($user) {
    try {
        return (Post "/api/auth/register" @{ fullName = $user.name; email = $user.email; phone = $user.phone; password = $password }).token
    } catch {
        # already registered from an earlier run: log in instead
        return (Post "/api/auth/login" @{ email = $user.email; password = $password }).token
    }
}

$users = @(
    @{ name = "H.M. Junaid Rahman"; email = "junaid@pettis.test"; phone = "+880 1712-345678"; pets = @(
        @{ name = "Bruno";  species = "Dog";    breed = "Golden Retriever"; ageYears = 3; careNotes = "Friendly with people. Allergic to chicken." },
        @{ name = "Mishti"; species = "Cat";    breed = "Persian";          ageYears = 2; careNotes = "Shy. Please keep her indoors." },
        @{ name = "Coco";   species = "Bird";   breed = "Cockatiel";        ageYears = 1; careNotes = "Needs a quiet, covered cage at night." },
        @{ name = "Snow";   species = "Rabbit"; breed = "Holland Lop";      ageYears = 2; careNotes = "Eats hay and fresh greens only." }
    )},
    @{ name = "Moinuddin Zarif"; email = "zarif@pettis.test"; phone = "+880 1811-222333"; pets = @(
        @{ name = "Luna";   species = "Dog";  breed = "Beagle";        ageYears = 3; careNotes = "Loves treats, follows anyone who has food." },
        @{ name = "Simba";  species = "Cat";  breed = "Maine Coon";    ageYears = 4; careNotes = "Very large but gentle." },
        @{ name = "Rocky";  species = "Dog";  breed = "German Shepherd"; ageYears = 5; careNotes = "Needs daily medication, please call owner." },
        @{ name = "Pip";    species = "Bird"; breed = "Budgerigar";    ageYears = 1; careNotes = "" }
    )},
    @{ name = "Anik Paul"; email = "anik@pettis.test"; phone = "+880 1911-444555"; pets = @(
        @{ name = "Tiger";  species = "Cat";    breed = "Bengal";          ageYears = 2; careNotes = "Can climb fences easily." },
        @{ name = "Max";    species = "Dog";    breed = "Labrador";        ageYears = 6; careNotes = "Deaf in one ear." },
        @{ name = "Daisy";  species = "Dog";    breed = "Pomeranian";      ageYears = 2; careNotes = "Afraid of loud noises." },
        @{ name = "Oreo";   species = "Rabbit"; breed = "Mini Rex";        ageYears = 1; careNotes = "" }
    )}
)

$firstTags = @()
foreach ($u in $users) {
    $token = GetToken $u
    foreach ($p in $u.pets) {
        $body = @{
            name = $p.name; species = $p.species; breed = $p.breed; ageYears = $p.ageYears
            ownerName = $u.name; ownerPhone = $u.phone; careNotes = $p.careNotes; alertsEnabled = $true
        }
        $pet = Post "/api/pets" $body $token
        Write-Host ("{0,-22} {1,-8} {2}" -f $u.name, $pet.name, $pet.tagCode)
        if ($p -eq $u.pets[0]) { $firstTags += $pet.tagCode }
    }
}

# Simulate finders scanning the first pet of each user (one also shares a location in Dhaka)
$i = 0
foreach ($tag in $firstTags) {
    Post "/api/public/pets/$tag/scan" @{} $null | Out-Null
    if ($i -eq 0) {
        Post "/api/public/pets/$tag/location" @{ latitude = 23.8103; longitude = 90.4125 } $null | Out-Null
    }
    $i++
    Start-Sleep -Seconds 1
}

Write-Host ""
Write-Host "Done. Log in at http://localhost:3000 with any of:"
foreach ($u in $users) { Write-Host ("  {0}  /  {1}" -f $u.email, $password) }