# AI StudyMate

An AI-powered study assistant built with **Java 25**, **Spring Boot**, **MySQL 8**, **Vanilla HTML/CSS/JS**, and the **Google Gemini API**. Paste study notes or upload a `.txt` file to generate one concise summary and exactly 10 interactive question-and-answer flashcards.

## Tech Stack

- **Frontend:** HTML5, CSS3, Vanilla JavaScript (Fetch API + FileReader API)
- **Backend:** Java 25, Spring Boot 4.1.0, Spring Web, Spring Data JPA, Hibernate, Spring `RestClient`, Jackson
- **Database:** MySQL 8
- **AI:** Google Gemini API (`gemini-2.5-flash` by default)

## Prerequisites

1. **Java 25** (`JAVA_HOME` pointing to JDK 25)
2. **Maven 3.9+**
3. **MySQL 8** running locally on port `3306`
4. **Google Gemini API key**

## Configuration

Set the following environment variables before running the application (see `.env.example`):

| Variable | Description | Default |
|---|---|---|
| `DB_URL` | JDBC URL for MySQL 8 | `jdbc:mysql://localhost:3306/ai_studymate?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` |
| `DB_USER` | MySQL username | `root` |
| `DB_PASSWORD` | MySQL password | *(empty)* |
| `GEMINI_API_KEY` | Google Gemini API key | *(empty — startup succeeds, generation returns HTTP 503 until set)* |
| `GEMINI_MODEL` | Gemini model ID | `gemini-2.5-flash` |
| `SERVER_PORT` | HTTP port | `8080` |

### PowerShell Example

```powershell
$env:DB_USER="root"
$env:DB_PASSWORD="your_mysql_password"
$env:GEMINI_API_KEY="your_gemini_api_key"
$env:GEMINI_MODEL="gemini-2.5-flash"

mvn spring-boot:run
```

Then open **http://localhost:8080** in your browser.

## Database Schema

`src/main/resources/schema.sql` initializes the two tables automatically on startup (`spring.sql.init.mode=always`), and Hibernate validates them (`spring.jpa.hibernate.ddl-auto=validate`):

- `study_notes` (`id`, `title`, `content`, `summary`, `created_at`)
- `flashcards` (`id`, `note_id`, `question`, `answer`, `created_at`) with `ON DELETE CASCADE`

## API Endpoints

- `POST /api/study/generate` — Generate a concise summary and 10 flashcards via Gemini
- `POST /api/notes` — Save a study note and its 10 flashcards
- `GET /api/notes` — List saved study materials
- `GET /api/notes/{id}` — Retrieve a saved study note and its 10 flashcards
- `DELETE /api/notes/{id}` — Delete a saved study note and its flashcards
