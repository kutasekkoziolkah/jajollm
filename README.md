# FreeLLM Android

Aplikacja natywna na Androida (Kotlin + Jetpack Compose) implementująca lokalny proxy serwer kompatybilny z OpenAI API, oparta na projekcie [freellmapi](https://github.com/tashfeenahmed/freellmapi).

## Funkcje

- **Lokalny serwer proxy** - Wystawia endpoint `http://127.0.0.1:8080/v1` kompatybilny z OpenAI API
- **Foreground Service** - Serwer działa w tle jako usługa systemowa z powiadomieniem
- **Wielu dostawców LLM** - Obsługa OpenAI, Google Gemini, Anthropic Claude oraz własnych endpointów OpenAI-compatible
- **Routing z failover** - Automatyczne przełączanie między dostawcami przy błędach/limity
- **UI Jetpack Compose** - Nowoczesny interfejs z Dashboardem, Ustawieniami, Logami i Test Chat
- **Logi na żywo** - Podgląd przychodzących zapytań w czasie rzeczywistym
- **Test Chat** - Wbudowany klient do testowania proxy

## Wymagania

- Android 8.0+ (API 26+)
- Android Studio Koala / Iguana lub nowsze
- JDK 17
- Android SDK 35

## Budowanie

### Lokalnie

```bash
# Klonuj repozytorium
git clone <repo-url>
cd FreeLLMAndroid

# Nadaj uprawnienia gradlew
chmod +x gradlew

# Zbuduj debug APK
./gradlew assembleDebug

# Zbuduj release APK
./gradlew assembleRelease
```

APK znajdziesz w:
- `app/build/outputs/apk/debug/app-debug.apk`
- `app/build/outputs/apk/release/app-release.apk`

### GitHub Actions

Workflow automatycznie buduje APK przy każdym pushu i tagu. Artefakty dostępne w zakładce Actions.

## Uruchamianie

1. Zainstaluj APK na urządzeniu/emulatorze
2. Otwórz aplikację FreeLLM Android
3. Przejdź do **Ustawień** i skonfiguruj:
   - Port serwera (domyślnie 8080)
   - Klucz API (opcjonalny, do autoryzacji lokalnych zapytań)
   - Dodaj dostawców LLM (OpenAI, Google, Anthropic, Custom)
4. Wróć do **Dashboardu** i naciśnij **Start serwera**
5. Serwer będzie dostępny pod `http://127.0.0.1:8080/v1`

## Testowanie endpointu

### cURL - Chat Completion (non-streaming)

```bash
curl -X POST http://127.0.0.1:8080/v1/chat/completions \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_API_KEY" \
  -d '{
    "model": "auto",
    "messages": [
      {"role": "user", "content": "Hello, how are you?"}
    ],
    "temperature": 0.7,
    "max_tokens": 100
  }'
```

### cURL - Chat Completion (streaming)

```bash
curl -X POST http://127.0.0.1:8080/v1/chat/completions \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_API_KEY" \
  -d '{
    "model": "auto",
    "messages": [
      {"role": "user", "content": "Tell me a story"}
    ],
    "stream": true
  }'
```

### cURL - List Models

```bash
curl -X GET http://127.0.0.1:8080/v1/models \
  -H "Authorization: Bearer YOUR_API_KEY"
```

### cURL - Health Check

```bash
curl -X GET http://127.0.0.1:8080/v1/health
```

## Konfiguracja dostawców

W ustawieniach aplikacji możesz dodać dowolną liczbę dostawców:

### OpenAI / OpenAI-compatible
- **Typ**: OpenAI / OpenAI-compatible / Custom
- **Klucz API**: Twój klucz OpenAI lub kompatybilny
- **Base URL**: (opcjonalnie) np. `https://api.openai.com/v1` lub własny endpoint
- **Modele**: Lista modeli oddzielonych przecinkami, np. `gpt-3.5-turbo,gpt-4`

### Google Gemini
- **Typ**: Google
- **Klucz API**: Klucz z Google AI Studio
- **Modele**: `gemini-pro,gemini-pro-vision`

### Anthropic Claude
- **Typ**: Anthropic
- **Klucz API**: Klucz z Anthropic Console
- **Modele**: `claude-3-haiku-20240307,claude-3-sonnet-20240229`

### Własny endpoint (Custom)
- **Typ**: Custom
- **Klucz API**: Klucz do Twojego endpointu
- **Base URL**: Pełny URL do `/v1` endpointu, np. `https://my-proxy.example.com/v1`
- **Modele**: Modele dostępne na Twoim endpointzie

## Strategie routingu

- **BALANCED** (domyślna) - Balans między szybkością i niezawodnością
- **FASTEST** - Preferuje najszybszego dostawcę
- **MOST_RELIABLE** - Preferuje najbardziej niezawodnego
- **PRIORITY** - Używa priorytetu dostawców
- **ROUND_ROBIN** - Rozrzuca zapytania cyklicznie

## Architektura

```
FreeLLMAndroid/
├── app/
│   ├── src/main/
│   │   ├── java/com/freellm/android/
│   │   │   ├── data/
│   │   │   │   ├── db/           # Room Database (Provider, ApiKey, Logs, Settings)
│   │   │   │   ├── model/        # Modele danych (OpenAI API)
│   │   │   │   └── repository/   # Repozytoria
│   │   │   ├── di/               # Hilt Dependency Injection
│   │   │   ├── server/
│   │   │   │   ├── provider/     # Implementacje dostawców (OpenAI, Google, Anthropic)
│   │   │   │   ├── route/        # Ktor Embedded Server routes
│   │   │   │   └── routing/      # Logika routingu i failover
│   │   │   ├── service/          # Foreground Service
│   │   │   └── ui/               # Jetpack Compose UI
│   │   └── res/                  # Zasoby (XML, strings, colors)
│   └── build.gradle.kts
├── .github/workflows/build.yml   # CI/CD
├── gradle.properties
├── settings.gradle.kts
└── build.gradle.kts
```

## Uprawnienia

Aplikacja wymaga następujących uprawnień:
- `INTERNET` - Komunikacja z dostawcami LLM
- `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_DATA_SYNC` - Uruchomienie serwera w tle
- `POST_NOTIFICATIONS` - Powiadomienie o statusie serwera
- `WAKE_LOCK` - Utrzymanie serwera przy wyłączonym ekranie
- `RECEIVE_BOOT_COMPLETED` - Auto-start po restarcie urządzenia

## Network Security Config

Aplikacja zezwala na ruch HTTP (cleartext) tylko dla:
- `127.0.0.1` (localhost)
- `localhost`
- `10.0.2.2` (emulator host)
- `10.0.3.2` (Genymotion host)

## Rozwiązywanie problemów

### Serwer nie startuje
- Sprawdź czy port nie jest zajęty (domyślnie 8080)
- Sprawdź logi w zakładce **Logi**
- Upewnij się, że masz dodanych dostawców z poprawnymi kluczami

### Błędy 401 Unauthorized
- Sprawdź czy klucz API w ustawieniach aplikacji zgadza się z tym w nagłówku `Authorization`
- Jeśli nie ustawiłeś klucza w aplikacji, nie wysyłaj nagłówka `Authorization`

### Brak dostępnych modeli
- Upewnij się, że dostawcy są włączone i mają poprawne klucze
- Sprawdź logi błędów walidacji kluczy

## Licencja

MIT License - zobacz plik LICENSE.

## Podziękowania

Oparte na projekcie [freellmapi](https://github.com/tashfeenahmed/freellmapi) by Tashfeen Ahmed.