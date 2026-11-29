# Campus LostLink

> **Lost happens. Found starts here.**

**Campus LostLink** is a campus-based lost-and-found web application built with **Java Spring Boot**, **Spring Data JPA**, **MySQL**, and a responsive **HTML5 / CSS3 / Vanilla JavaScript** frontend. It allows students to report missing belongings, post found items, enter their name in the **Your name** field, upload item photos, browse and filter reported items, and manage their own reports securely using per-report private ownership keys — without requiring user accounts or login.

---

## 1. Key Features

- **No Demonstration or Sample Reports**:
  - The application contains zero hardcoded mock reports and zero automatic database seeders.
  - Only actual user-submitted reports stored in MySQL (`campus_lostlink.items`) are displayed.
  - When no reports exist, the noticeboard displays: *"No reports yet. Be the first to report a lost or found item!"*
- **Report a Lost or Found Item (with Visible "Your name" Field)**:
  - Includes a visible, required **Your name** input field (`name="postedBy"`, `placeholder="Enter your full name"`) placed right after **Handover or contact instructions** and before the photo upload section.
  - Displays **`Posted by: [Full Name]`** on report cards and in the report details modal, and allows searching reports by the reporter's name.
  - Validates report dates against `Asia/Manila` time so today's Philippine date and past dates are accepted while future dates are rejected.
- **Live Report Statistics & 4 Separated Browsing Sections**:
  - Displays live database counters for **TOTAL REPORTS**, **LOST REPORTS**, and **FOUND REPORTS** on both the Noticeboard (`board.html`) and Homepage (`index.html`).
  - Organizes reports into four distinct sections: **All items** (active Lost and active Found reports only), **Lost** (active Lost reports only), **Found** (active Found reports only), and **Returned / Claimed** (completed Lost reports marked `Returned` and completed Found reports marked `Claimed`).
- **Simplified Type-Specific Status Action Button**:
  - Removed the redundant status dropdown and update button from the report details modal.
  - Displays a single green action button to the report owner depending on report type and status: **Mark as Returned ✓** (for active Lost reports), **Mark as Claimed ✓** (for active Found reports), or **Reopen Report** (for completed reports), with backend validation rejecting invalid status transitions.
- **Full-Size Image Viewer / Lightbox**:
  - Clicking any uploaded photo on a Lost-item report card, Found-item report card, Homepage recent report card, or inside the Report Details modal opens a centered full-size image viewer (`object-fit: contain`) displaying the original uploaded image without stretching, distorting, or cropping.
  - Supports both landscape and portrait images responsively across desktop, tablet, and mobile screens.
  - Can be closed via the top-right `×` button, clicking the dark backdrop outside the image, or pressing `Escape`, while preventing background page scrolling when open.
- **Per-Report Private Ownership Keys (No Login Required)**:
  - Ownership is **never** verified by the public `postedBy` name.
  - When a new report is submitted (`POST /api/items/lost`, `POST /api/items/found`, or `POST /api/reports`), the Spring Boot backend generates a cryptographically secure 256-bit random private owner key (`SecureRandom`), stores **only** its SHA-256 hex digest in MySQL (`owner_token_hash`), and returns the raw `ownerToken` **only once** in the creation response.
  - Public endpoints (`GET /api/items`, `GET /api/items/{id}`, `GET /api/items/search`) never return `ownerToken` or `ownerTokenHash`.
  - The creator's browser stores the private owner key silently in `localStorage` (`campus-lostlink-owner-keys`) indexed by the specific report ID, and verifies ownership per report ID against the backend (`POST /api/items/{id}/verify-owner`).
  - Only reports verified as owned by the current browser display **Update Report Status** controls, **Mark as returned**, **Edit report**, and **Delete report** buttons. Other visitors see the current **Report Status** as read-only information and never see management buttons or private-key details.
  - Every `PUT /api/items/{id}`, `PUT`/`PATCH /api/items/{id}/status`, and `DELETE /api/items/{id}` request must include the private owner key in the `X-Report-Owner-Token` HTTP header. The backend hashes the supplied token with SHA-256 and compares it in constant time against `owner_token_hash`, rejecting missing or non-matching keys with **`HTTP 403 Forbidden`**.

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
