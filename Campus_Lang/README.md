# Campus LostLink

> **Lost happens. Found starts here.**

**Campus LostLink** is a full-stack, campus-based lost-and-found web application built with **Java Spring Boot**, **Spring Data JPA**, **MySQL**, and a responsive **HTML5 / CSS3 / Vanilla JavaScript** frontend. It allows students and campus staff to report missing belongings, post found items, upload item photos, browse and filter the live noticeboard, update report statuses (`Active / Open`, `Claimed`, `Returned / Resolved`), and reconnect lost belongings with their rightful owners.

---

## 1. Project Features

- **Live Homepage & Noticeboard**: Displays real-time lost and found item reports stored in MySQL, with automatic custom SVG illustrations for reports without photos and full image display for reports with uploaded photos.
- **Report a Lost or Found Item**: Validated submission form supporting item name, category, location, date lost/found, description, handover/contact instructions, and an optional photo upload.
- **End-to-End Photo Upload System**: Client-side image preview and compression combined with server-side validation (MIME type, file extension, magic-byte header verification, and 5 MB limit) stored with unique UUID filenames in `backend/uploads/`.
- **Search, Filter, and Sort**:
  - Keyword search across item name, description, category, and campus location.
  - Filter tabs for **All items**, **Lost**, **Found**, **Returned**, and **My reports**.
  - Category filter (`Personal items`, `Electronics`, `School essentials`, `Clothing`, `Other`).
  - Date sorting (`Newest first`, `Oldest first`).
- **Detailed Item View & Smart Match Suggestions**:
  - View complete report details, contact/handover instructions, report type, and current status.
  - Automatically suggests **Possible Connections** (opposite-type reports in the same category with matching keywords).
- **Report Status Management**:
  - Update any report's status between **Active (`OPEN`)**, **Claimed (`CLAIMED`)**, and **Returned / Resolved (`RESOLVED`)**, persisted immediately to MySQL.
- **Edit and Delete Reports**:
  - Edit existing reports in-place (including replacing or removing the uploaded photo).
  - Delete reports with confirmation and automatic cleanup of the associated image file on disk.

---

## 2. Technologies Used

| Layer | Technology |
|---|---|
| **Frontend** | HTML5, CSS3, Vanilla JavaScript (ES6+, `fetch()` API, `FormData`, `<dialog>`) |
| **Backend** | Java 25, Spring Boot 4.2.0, Spring Web MVC, Spring Data JPA (Hibernate), Jakarta Bean Validation |
| **Database** | MySQL 8+ (`campus_lostlink`) |
| **Build Tool** | Apache Maven (`mvnw` / `mvnw.cmd`) |

---

## 3. Project Folder Structure

```text
Campus_LostLink/
│
├── index.html                                    # Homepage (Hero, How it works, Live Recent Reports)
├── board.html                                    # Campus Noticeboard (Search, Filters, Modals, CRUD)
├── style.css                                     # Complete application stylesheet
├── script.js                                     # Frontend API integration & UI logic
├── README.md                                     # Project documentation
├── .gitignore                                    # Git ignore rules
│
├── database/
│   └── campus_lostlink.sql                       # SQL script to create the MySQL database & table
│
└── backend/
    ├── pom.xml                                   # Maven configuration & dependencies
    ├── mvnw / mvnw.cmd                           # Maven Wrapper scripts
    ├── uploads/                                  # Server-side storage for uploaded item photos
    │
    └── src/
        ├── main/
        │   ├── java/
        │   │   └── campus_lostlink/
        │   │       ├── BackendApplication.java               # Main Spring Boot entry point
        │   │       ├── config/
        │   │       │   ├── WebConfig.java                    # Static /uploads/** handler & CORS config
        │   │       │   └── DataInitializer.java              # Initial database check & campus seed data
        │   │       ├── controller/
        │   │       │   └── LostLinkController.java           # REST API endpoints (/api/items & /api/reports)
        │   │       ├── dto/
        │   │       │   ├── ItemRequest.java                  # Validated request DTO
        │   │       │   └── ItemResponse.java                 # Response DTO
        │   │       ├── enums/
        │   │       │   ├── ReportType.java                   # LOST, FOUND
        │   │       │   └── ReportStatus.java                 # OPEN, CLAIMED, RESOLVED
        │   │       ├── exception/
        │   │       │   ├── ResourceNotFoundException.java    # 404 exception
        │   │       │   └── GlobalExceptionHandler.java       # Centralized JSON error responses
        │   │       ├── model/
        │   │       │   ├── Item.java                         # Abstract parent JPA entity
        │   │       │   ├── LostItem.java                     # Concrete LostItem subclass
        │   │       │   └── FoundItem.java                    # Concrete FoundItem subclass
        │   │       ├── repository/
        │   │       │   └── ItemRepository.java               # Spring Data JPA repository
        │   │       └── service/
        │   │           ├── ItemService.java                  # Service layer interface
        │   │           ├── LostAndFoundManager.java          # Service layer implementation
        │   │           └── PhotoStorageService.java          # Image validation & disk storage service
        │   │
        │   └── resources/
        │       ├── application.properties                    # Spring Boot & MySQL configuration
        │       └── static/                                   # Same-origin static frontend served on :8080
        │           ├── index.html
        │           ├── board.html
        │           ├── style.css
        │           └── script.js
        │
        └── test/
            └── java/
                └── campus_lostlink/
                    └── BackendApplicationTests.java          # JUnit 5 & Spring Boot integration tests
```

---

## 4. Prerequisites

1. **Java JDK 21 or newer** (JDK 25 / 26 supported).
2. **MySQL Server 8.0+** running on `localhost:3306`.
3. **Maven** (optional — the project includes the Maven Wrapper `mvnw.cmd` / `./mvnw`).

---

## 5. MySQL Configuration & Database Creation

### Step 1: Create the Database
Open MySQL Workbench or the MySQL CLI and run the script in `database/campus_lostlink.sql`:

```sql
CREATE DATABASE IF NOT EXISTS campus_lostlink
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;
```

### Step 2: Configure MySQL Credentials
In `backend/src/main/resources/application.properties`, the database connection uses environment variables with local defaults:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/campus_lostlink?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD:jermaineauthentic200710!!!!!}
spring.jpa.hibernate.ddl-auto=update
```

To override credentials using environment variables in PowerShell before running:
```powershell
$env:DB_USERNAME="root"
$env:DB_PASSWORD="your_mysql_password"
```

> **Schema Updates (`ddl-auto=update`)**: Hibernate is configured with `update` rather than `create` or `create-drop` so your existing reports and data are never erased when the backend restarts.

---

## 6. How to Build, Test, and Run the Application

### 1. Run Automated Tests
Open a terminal in the `backend` folder and run:
```powershell
cd "c:\Users\jermaine encinares\Downloads\Campus_LostLink\backend"
.\mvnw.cmd clean test
```

### 2. Start the Spring Boot Backend
```powershell
cd "c:\Users\jermaine encinares\Downloads\Campus_LostLink\backend"
.\mvnw.cmd spring-boot:run
```

### 3. Access the Website
Once Spring Boot is running on port `8080`, you can open the application in two ways:
- **Direct Same-Origin via Spring Boot (Recommended)**:
  - Homepage: `http://localhost:8080/index.html` (or `http://localhost:8080/`)
  - Noticeboard (Second Page): `http://localhost:8080/board.html`
- **Via VS Code Live Server (Port 5501)**:
  - Homepage: `http://127.0.0.1:5501/index.html`
  - Noticeboard (Second Page): `http://127.0.0.1:5501/board.html`

---

## 7. REST API Endpoints

The backend supports both `/api/items` and `/api/reports` paths:

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/health` | Health check confirming backend status |
| `GET` | `/api/items` or `/api/reports` | Retrieve all reports (supports `?type=`, `?category=`, `?status=`, `?keyword=`) |
| `GET` | `/api/items/{id}` or `/api/reports/{id}` | Retrieve a specific report by ID |
| `GET` | `/api/items/search?keyword=...` | Search reports across name, description, category, and location |
| `POST` | `/api/items/lost` | Submit a new lost-item report (JSON) |
| `POST` | `/api/items/found` | Submit a new found-item report (JSON) |
| `POST` | `/api/reports` | Create a lost or found report (supports JSON or `multipart/form-data`) |
| `POST` | `/api/photos` | Upload a single report photo (`multipart/form-data`, field `file`) |
| `PUT` | `/api/items/{id}` or `/api/reports/{id}` | Update an existing report's details and photo |
| `PUT` / `PATCH` | `/api/items/{id}/status?status=...` | Update report status (`OPEN`, `CLAIMED`, `RESOLVED`) |
| `DELETE` | `/api/items/{id}` or `/api/reports/{id}` | Delete a report and remove its stored photo file |

---

## 8. Object-Oriented Programming (OOP) Principles Demonstrated

1. **Encapsulation**:
   - Demonstrated in `Item`, `ItemRequest`, `ItemResponse`, `LostAndFoundManager`, and `PhotoStorageService`.
   - All entity and DTO fields (`itemId`, `itemName`, `category`, `description`, `location`, `dateReported`, `status`, `imagePath`, `contact`) are `private` and accessed through getters and setters with status and input validation.
   - `PhotoStorageService` encapsulates file-system paths, magic-byte validation, and file deletion logic inside private helper methods.

2. **Inheritance**:
   - Demonstrated by the abstract parent class `campus_lostlink.model.Item` and its concrete subclasses `campus_lostlink.model.LostItem` and `campus_lostlink.model.FoundItem`.
   - Uses JPA `@Inheritance(strategy = InheritanceType.SINGLE_TABLE)` with `@DiscriminatorColumn(name = "item_type")`, storing both `LOST` and `FOUND` items in the `items` table while sharing common attributes and constructors from `Item`.

3. **Polymorphism**:
   - **Method Overriding (Runtime Polymorphism)**: `LostItem` and `FoundItem` override `getType()` (returning `"Lost"` vs. `"Found"`) and `displayDetails()` from `Item`. `LostAndFoundManager` and `ItemRepository` process `Item` references polymorphically regardless of subclass.
   - **Method Overloading (Compile-Time Polymorphism)**: `Item` provides overloaded constructors, and `LostAndFoundManager` overloads `searchItems(String keyword)` and `searchItems(String type, String category, String status, String keyword)`.

4. **Abstraction**:
   - Demonstrated by the `abstract class Item` (which defines the template and abstract `getType()` contract for all reports) and the `ItemService` / `ItemRepository` interfaces (which decouple `LostLinkController` from database and service implementation details).

---

## 9. Image Upload & Project Limitations

- **Image Upload Constraints**: Maximum 1 photo per report, up to 5 MB. Accepted formats are **JPG/JPEG, PNG, and WebP**, verified by both MIME content type and binary magic-byte headers.
- **Public Classroom Demonstration Access**: Because this university project does not use a login/authentication system, report creation, status updates, editing, and deletion are publicly accessible on the noticeboard. In a production deployment, authentication and ownership checks would restrict editing and deletion to the report creator or campus administrators.
