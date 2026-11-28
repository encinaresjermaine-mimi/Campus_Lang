# Campus LostLink

> **Lost happens. Found starts here.**

**Campus LostLink** is a campus-based lost-and-found web application built with **Java Spring Boot**, **Spring Data JPA**, **MySQL**, and a responsive **HTML5 / CSS3 / Vanilla JavaScript** frontend. It allows students to report missing belongings, post found items, enter their name in the **Posted By** field, upload item photos, browse and filter reported items, edit or update statuses, and reconnect lost belongings with their rightful owners.

---

## 1. Key Features

- **Live Homepage & Noticeboard**: Displays real-time lost and found item reports retrieved from MySQL (`campus_lostlink.items`).
- **Report a Lost or Found Item (with Posted By Field)**:
  - Includes a required **Posted By** input field (`placeholder="Enter your full name"`) on both Lost and Found item reports.
  - Validates that the author name and all required fields are non-empty, trims extra whitespace, and saves the author name in MySQL (`posted_by`).
  - No account, login, or authentication is required.
- **Author Displayed on Published Reports**:
  - Displays **`Posted by: [Full Name]`** on report cards and in the individual report details view.
- **Edit, Update Status, and Delete Reports**:
  - Editing a report pre-populates the existing **Posted By** author name along with all other report fields, allows editing the author name, and saves changes to MySQL without erasing existing report information or photos.
  - Supports updating report status (`Active / OPEN`, `Claimed / CLAIMED`, `Returned / RESOLVED`) and deleting reports with confirmation.

---

## 2. How to Run the Application

### 1. Run Automated Tests
```powershell
cd "c:\Users\jermaine encinares\Downloads\Campus_LostLink\backend"
.\mvnw.cmd clean test
```

### 2. Start the Spring Boot Backend
```powershell
cd "c:\Users\jermaine encinares\Downloads\Campus_LostLink\backend"
.\mvnw.cmd spring-boot:run
```

### 3. Open the Website
- **Homepage:** http://localhost:8080/index.html (or http://127.0.0.1:5501/index.html)
- **Campus Noticeboard:** http://localhost:8080/board.html (or http://127.0.0.1:5501/board.html)
