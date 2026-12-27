# AI-Powered Resume Analyzer & Job Matcher

A full-stack web application built with **React.js (Vite)**, **Java Spring Boot**, **Apache PDFBox**, **MySQL**, and the **Gemini API**. Upload a resume PDF, save or select a job description, and run real AI-powered resume analysis, deterministic skill matching, personalized improvement suggestions, and interview preparation.

> **Status:** Phases 1–7 complete.

---

## Features

1. **PDF Resume Upload & Text Extraction:** In-memory Apache PDFBox extraction with `.pdf`, MIME type, `%PDF-` signature, empty-file, encrypted/corrupted/image-only PDF, and `5 MB` size validation.
2. **Job Description Management:** Save new job descriptions and retrieve previously saved entries from MySQL (`resume_analyzer`) with input validation.
3. **AI Resume Analysis (Gemini):** Grounded, structured JSON extraction covering candidate summary, relevant skills, relevant experience/projects, education relevance, strengths, and areas needing improvement.
4. **Deterministic Skill Matching & Score Calculation:** Extracts required skills from the saved job description via Gemini, normalizes case/whitespace/parenthetical forms in Java, partitions matched vs. missing skills, and computes a transparent percentage score: `(matchedSkillCount / totalRequiredSkills) * 100`.
5. **AI Improvement Suggestions & Interview Prep:** Generates tailored resume improvement tips, practical missing-skill recommendations, and technical/project-based interview questions with expandable answer guidance.
6. **Responsive React Dashboard:** Live backend health indicator, step-by-step input workspace, full sequential analysis pipeline (`Analysis → Skill Match → Suggestions`), per-step loading states, clear error messages, and individual retry buttons that reuse earlier successful outputs.

---

## Technology Stack

- **Frontend:** React 19, Vite 6, Fetch API, responsive CSS
- **Backend:** Java (JDK 23), Spring Boot 4.2.1 (WebMVC, Data JPA, Validation), Maven Wrapper (`mvnw.cmd`)
- **PDF Processing:** Apache PDFBox 3.0.4 (processed in memory; PDFs are not saved to disk)
- **Database:** MySQL Server 8.0
- **AI Integration:** Google Gemini Developer API (`gemini-3.5-flash-lite` by default, backend-only via `x-goog-api-key` header)

---

## Project Structure

```text
AI-Resume-Analyzer/
├── .gitignore                  # Excludes secrets, build outputs, node_modules, PDFs, response dumps
├── .env.example                # Environment variable template (safe placeholders only)
├── README.md                   # Project documentation and setup instructions
├── backend/                    # Java + Spring Boot REST API (includes Maven Wrapper)
│   ├── mvnw / mvnw.cmd         # Maven Wrapper scripts (no global Maven install needed)
│   ├── pom.xml                 # Backend dependencies and build configuration
│   └── src/
│       ├── main/java/com/resumeanalyzer/
│       │   ├── config/         # CORS configuration
│       │   ├── controller/     # REST endpoints (health, resumes, job-descriptions, analysis, skill-match, suggestions)
│       │   ├── dto/            # Request & response records with Bean Validation
│       │   ├── exception/      # Custom exceptions & global error handling
│       │   ├── model/          # JPA entity (JobDescription)
│       │   ├── repository/     # Spring Data JPA repository
│       │   ├── service/        # PDF extraction, JD service, Gemini client, analysis, skill match, suggestions
│       │   └── ResumeAnalyzerBackendApplication.java
│       ├── main/resources/
│       │   └── application.properties
│       └── test/java/com/resumeanalyzer/
│           ├── controller/     # MockMvc controller tests
│           └── service/        # Unit tests (no real API key required)
└── frontend/                   # React.js dashboard powered by Vite
    ├── .env.example            # Frontend API base URL template
    ├── package.json
    ├── vite.config.js
    └── src/
        ├── components/         # Upload, Job Description, Analysis, Skill Match, Suggestions components
        ├── services/           # API client (api.js) and Node unit tests (api.test.js)
        ├── App.jsx             # Dashboard workflow & per-step retry orchestration
        └── index.css           # Responsive light UI styles
```

---

## Prerequisites

- **Java JDK 23** (set `JAVA_HOME`, e.g. `C:\Program Files\Java\jdk-23`)
- **Node.js** (with `npm`)
- **MySQL Server 8.0**
- **Google Gemini API key** (stored strictly in backend environment variables)

*(Maven is **not** required globally because `backend/mvnw.cmd` is included.)*

---

## API Endpoints

Base URL: `http://localhost:8081/api`

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/health` | Backend health check |
| `POST` | `/api/resumes/extract` | Upload a resume PDF (`multipart/form-data`, field `file`) and extract text |
| `POST` | `/api/job-descriptions` | Validate and save a job description in MySQL |
| `GET` | `/api/job-descriptions` | List saved job descriptions (newest first) |
| `GET` | `/api/job-descriptions/{id}` | Retrieve a single saved job description by ID |
| `POST` | `/api/analysis` | Run grounded Gemini resume analysis against a saved job description |
| `POST` | `/api/skill-match` | Extract required JD skills and compute deterministic skill match score |
| `POST` | `/api/suggestions` | Generate improvement tips, missing-skill advice, and interview Q&A |

---

## Setup & Running Locally

### 1. Backend (Spring Boot on Port `8081`)

Ensure MySQL Server 8.0 is running locally. In PowerShell, configure your environment variables (never commit real values) and start the server:

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-23"
$env:SERVER_PORT = "8081"
$env:DB_URL = "jdbc:mysql://localhost:3306/resume_analyzer?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
$env:DB_USERNAME = "root"
$env:DB_PASSWORD = "your_mysql_password"
$env:CORS_ALLOWED_ORIGINS = "http://localhost:5173"
$env:GEMINI_API_KEY = "your_gemini_api_key"
# Optional override:
# $env:GEMINI_MODEL = "gemini-3.5-flash-lite"

cd backend
.\mvnw.cmd spring-boot:run
```

*(Port `8081` is recommended on Windows systems where port `8080` may be occupied by Oracle Database Listener. Hibernate automatically creates the `job_descriptions` table on startup.)*

Health check: `GET http://localhost:8081/api/health`

### 2. Frontend (React + Vite on Port `5173`)

In a separate PowerShell terminal:

```powershell
cd frontend
npm install
npm run dev
```

*(Optionally copy `frontend/.env.example` to `frontend/.env` to customize `VITE_API_BASE_URL`, which defaults to `http://localhost:8081/api`.)*

Open `http://localhost:5173` in your browser.

---

## Running Tests & Builds

### Backend Tests (97 unit & MockMvc tests, no real API key required)

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-23"
cd backend
.\mvnw.cmd test "-Dtest=HealthControllerTest,ResumeControllerTest,ResumeTextExtractionServiceTest,JobDescriptionControllerTest,JobDescriptionServiceTest,GeminiClientTest,ResumeAnalysisServiceTest,ResumeAnalysisControllerTest,SkillMatchServiceTest,SkillMatchControllerTest,SuggestionsServiceTest,SuggestionsControllerTest"
```

### Frontend Tests & Production Build

```powershell
cd frontend
node --test src/services/api.test.js
npm run build
```

---

## Development Phases

- [x] **Phase 1:** Foundation & Setup (project skeleton, Maven Wrapper, MySQL config, CORS, health check, React Vite connection)
- [x] **Phase 2:** Resume PDF Upload & Text Extraction (Apache PDFBox in-memory extraction & validation)
- [x] **Phase 3:** Job Description Input & Database Persistence (MySQL + Spring Data JPA)
- [x] **Phase 4:** Gemini API Integration (grounded structured analysis, backend-only API key, sanitized error logging)
- [x] **Phase 5:** Skill Matching & Score Calculation (deterministic Java comparison & transparent percentage)
- [x] **Phase 6:** AI Suggestions & Interview Questions (improvement tips, missing-skill advice, Q&A with answer guidance)
- [x] **Phase 7:** Frontend Dashboard & Integration (React UI, full pipeline, per-step retry, error handling, responsive layout)

---

## Security Notes

- Never commit `.env` files, API keys, database passwords, PDF resumes, or saved JSON responses containing resume text.
- All Gemini API requests run strictly on the Spring Boot backend using the `x-goog-api-key` HTTP header.
- Upstream error logging sanitizes and redacts any API keys or `key=` query parameters and never logs prompts, headers, or resume content.
