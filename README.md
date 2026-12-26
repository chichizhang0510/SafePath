# 🛡️ SafePath - Intelligent Safe Route Planning System

![SafePath Banner](https://img.shields.io/badge/SafePath-Route%20Safety%20Intelligence-8b9cff?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-21-orange?style=flat-square)
![Maven](https://img.shields.io/badge/Maven-3.x-red?style=flat-square)
![Database](https://img.shields.io/badge/Database-MySQL-blue?style=flat-square)
![License](https://img.shields.io/badge/License-MIT-green?style=flat-square)

## 📋 Table of Contents

- [Mission & Vision](#mission--vision)
- [Core Features](#core-features)
- [Technology Stack](#technology-stack)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
- [API Documentation](#api-documentation)
- [Contributing](#contributing)

---

## 🎯 Mission & Vision

**SafePath** is an intelligent route planning system designed to enhance personal safety in urban environments. By analyzing historical crime data and real-time 911 incident reports in Seattle, SafePath provides users with **risk-scored route recommendations** to help them make informed decisions about their travel paths.

### 🌟 Core Objectives

- **Safety First**: Prioritize user safety by identifying and avoiding high-risk areas
- **Data-Driven**: Leverage real crime data and 911 reports for accurate risk assessment
- **User-Friendly**: Provide intuitive visualizations and easy-to-understand safety metrics
- **Real-Time Updates**: Support continuous data updates through ETL pipelines

---

## 🚀 Core Features

### 1. 🗺️ Interactive Risk-Based Route Planning

- **Multi-Route Comparison**: Get up to 3 alternative routes with individual risk scores
- **Visual Risk Indicators**: Color-coded routes (teal for safe, purple-blue for moderate, purple-red for high risk)
- **Smart Sorting**: Routes automatically sorted by safety (lowest risk first)
- **Auto-Zoom**: Map automatically adjusts to display full route from origin to destination

### 2. 📊 Crime Data Visualization

- **Interactive Crime Map**: Real-time display of crime incidents within selected radius
- **Filterable Data**:
  - Distance: 500m to 30km radius
  - Time Range: Last 24 hours to 180 days
- **Detailed Crime Cards**: View crime type, severity, location, and timestamp
- **Dynamic Updates**: Crime markers update automatically when filters change

### 3. 📈 Risk Scoring System

- **Street Segment Risk Analysis**: Granular risk scores for individual road segments
- **Route-Level Aggregation**: Comprehensive risk assessment for entire routes
- **High-Risk Alerts**: Identify and highlight dangerous segments within routes
- **Risk Badges**: Clear visual indicators (Safe, Low, Medium, High)

### 4. 📤 ETL Data Upload

- **Historical Crime Data**: Upload SPD (Seattle Police Department) crime CSV files
- **Real-Time 911 Data**: Upload Seattle fire department 911 incident CSV files
- **Progress Tracking**: Loading animations and detailed upload statistics
- **User-Friendly Interface**: Drag-and-drop file upload with result visualization

### 5. 🎨 Modern UI/UX

- **Purple-Blue Theme**: Consistent, professional color scheme
- **Glassmorphism Effects**: Transparent, blurred backgrounds for modern aesthetics
- **Smooth Animations**: Micro-interactions for enhanced user experience
- **Responsive Design**: Optimized for various screen sizes

---

## 🛠 Technology Stack

### Backend

- **Language**: Java 21
- **Web Framework**: Jakarta Servlet 6.0 / JSP
- **Server**: Jetty 11 (Jakarta Servlet)
- **Database**: MySQL with HikariCP connection pooling
- **Build Tool**: Maven 3.x
- **Data Processing**: Custom ETL processors with CSV parsing

### Frontend

- **UI Framework**: Vanilla JavaScript (ES6 Modules)
- **Mapping**: Google Maps JavaScript API
- **Styling**: Custom CSS3 with modern effects
  - Gradients & Glassmorphism
  - 3D Transforms & Animations
  - Flexbox Layouts

### Database Schema

- **CrimeReport**: Historical crime incidents with geospatial coordinates
- **RealTimeFireReport**: Real-time 911 fire/emergency incidents
- **StreetSegmentRisk**: Pre-calculated risk scores for road segments
- **AppUser**: User account management
- **UserAlert**: User-configured safety alerts

---

## 📁 Project Structure

```
safepath-jdbc/
├── src/
│   ├── main/
│   │   ├── java/com/safepathjdbc/
│   │   │   ├── dao/                    # Data Access Objects
│   │   │   │   ├── AppUserDao.java
│   │   │   │   ├── CrimeReportDao.java
│   │   │   │   └── StreetSegmentRiskDao.java
│   │   │   ├── dto/                    # Data Transfer Objects
│   │   │   │   ├── RouteRiskResponse.java
│   │   │   │   └── GoogleRouteRequest.java
│   │   │   ├── etl/                    # ETL Processors
│   │   │   │   ├── RealTimeEtlProcessor.java
│   │   │   │   └── SpdCrimeEtlProcessor.java
│   │   │   ├── model/                  # Domain Models
│   │   │   │   ├── CrimeReport.java
│   │   │   │   └── StreetSegmentRisk.java
│   │   │   ├── service/                # Business Logic
│   │   │   │   ├── RouteRiskServiceJdbc.java
│   │   │   │   └── RiskScoreUpdateServiceJdbc.java
│   │   │   ├── servlet/                # HTTP Servlets
│   │   │   │   ├── CrimeReportServlet.java
│   │   │   │   ├── RouteRiskServlet.java
│   │   │   │   └── EtlServlet.java
│   │   │   └── util/                   # Utilities
│   │   │       ├── ConnectionManager.java
│   │   │       ├── CoordinateConverter.java
│   │   │       └── PolylineDecoder.java
│   │   ├── resources/
│   │   │   ├── application.properties  # Database config
│   │   │   └── init_schema_if_not_exists.sql
│   │   └── webapp/
│   │       ├── index.jsp               # Main HTML page
│   │       ├── style.css               # Global styles
│   │       ├── js/
│   │       │   ├── map.js             # Map & routing logic
│   │       │   ├── crime.js           # Crime data handling
│   │       │   └── etl.js             # ETL upload UI
│   │       └── WEB-INF/
│   │           └── web.xml            # Servlet mappings
│   └── test/                           # Unit tests
├── database/                           # H2 database files
│   └── safepathdb.mv.db
├── database-manipulation/              # SQL scripts
│   ├── create_table.sql
│   └── init_schema_if_not_exists.sql
├── data-process-insert/               # Python ETL scripts
│   ├── etl_spd_crime.py
│   └── etl_realtime.py
├── pom.xml                            # Maven configuration
├── run.sh                             # Quick start script
├── FRONTEND_API_GUIDE.md             # Frontend API documentation
├── ROUTE_RISK_API.md                 # Risk scoring API docs
└── README.md                          # This file
```

---

## 🚀 Getting Started

### Prerequisites

Before running SafePath, ensure you have the following installed:

- **Java 21** (OpenJDK recommended)

  ```bash
  # macOS (using Homebrew)
  brew install openjdk@21

  # Verify installation
  java -version
  ```

- **Maven 3.x**

  ```bash
  # macOS (using Homebrew)
  brew install maven

  # Verify installation
  mvn -version
  ```

### Quick Start (Recommended)

The fastest way to run SafePath is using the provided shell script:

```bash
# Make script executable (first time only)
chmod +x run.sh

# Run the application
./run.sh
```

The script will:

1. ✅ Verify Java 21 installation
2. ✅ Check Maven availability
3. ✅ Start Jetty server on port **9090**
4. ✅ Initialize database schema automatically

### Manual Start

If you prefer to run manually:

```bash
# 1. Set Java Home (macOS example)
export JAVA_HOME=/opt/homebrew/Cellar/openjdk@21/21.0.7/libexec/openjdk.jdk/Contents/Home

# 2. Clean and build
mvn clean package

# 3. Run Jetty server
mvn jetty:run
```

### Accessing the Application

Once the server starts successfully, open your browser and navigate to:

- **Main Application**: [http://localhost:9090](http://localhost:9090)
- **Crime API**: [http://localhost:9090/crime-report?action=list](http://localhost:9090/crime-report?action=list)
- **Route Risk API**: [http://localhost:9090/route-risk](http://localhost:9090/route-risk)

**To stop the server**: Press `Ctrl+C` in the terminal

---

## 🔧 Configuration

### Database Configuration

Copy `.env.example` to `.env` and set credentials. Environment variables override `src/main/resources/application.properties`.

```bash
JDBC_URL=jdbc:mysql://localhost:3306/SafePath?useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
JDBC_USERNAME=safepath
JDBC_PASSWORD=change_me
```

The Python ETL scripts read `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, and `DB_PASSWORD`. The Java risk-score job passes those values through when it starts the script.

Optional: set `SAFEPATH_ADMIN_TOKEN` to require header `X-Admin-Token` on `/api/admin/*` and `/etl/*`.

### Google Maps API Key

Update the API key in `src/main/webapp/index.jsp`:

```jsp
<script src="https://maps.googleapis.com/maps/api/js?key=YOUR_API_KEY&libraries=places"></script>
```

---

## 📖 API Documentation

### REST Endpoints

#### 1. Crime Report API

- **GET** `/crime-report?action=list` - List all crime reports
- **GET** `/crime-report?action=filter&lat={lat}&lon={lon}&radius={radius}` - Filter crimes by location
- **GET** `/crime-report?action=types` - Get crime type categories
- **POST** `/crime-report` - Create new crime report

#### 2. Route Risk Scoring API

- **POST** `/route-risk` - Calculate explainable risk scores for routes and return Fastest / Safest / Balanced recommendations
- **POST** `/api/trips` - Start a Safe Arrival trip timer
- **GET** `/api/trips/{shareToken}` - Read shareable trip status
- **POST** `/api/trips/{tripId}/check-in` - Mark arrival
- **POST** `/api/trips/{tripId}/sos` - Trigger an SOS alert
  ```json
  {
    "routes": [
      {
        "summary": "I-5 N",
        "legs": [
          {
            "steps": [
              {
                "instructions": "Head north on 5th Ave",
                "start_location": { "lat": 47.6062, "lng": -122.3321 },
                "end_location": { "lat": 47.6205, "lng": -122.3493 }
              }
            ]
          }
        ]
      }
    ]
  }
  ```

#### 3. ETL Upload API

- **POST** `/etl/spd-crime` - Upload SPD historical crime data (CSV)
- **POST** `/etl/realtime-911` - Upload real-time 911 incident data (CSV)

For detailed API documentation, see:

- [FRONTEND_API_GUIDE.md](./FRONTEND_API_GUIDE.md)
- [ROUTE_RISK_API.md](./ROUTE_RISK_API.md)

---

## 💻 Development

### Building the Project

```bash
# Clean and compile
mvn clean compile

# Run tests
mvn test

# Package as WAR
mvn package
```

### Database Management

```bash
# Initialize/reset database schema
# SQL scripts are in database-manipulation/
# Schema auto-initializes on first startup
```

### Adding New Dependencies

Edit `pom.xml` and run:

```bash
mvn clean install
```

---

## 📊 Data Schema

### CrimeReport Table

| Column         | Type         | Description                 |
| -------------- | ------------ | --------------------------- |
| reportNumber   | VARCHAR(50)  | Unique crime report ID (PK) |
| latitude       | DOUBLE       | Crime location latitude     |
| longitude      | DOUBLE       | Crime location longitude    |
| offenseTypes   | VARCHAR(500) | Crime type categories       |
| reportDateTime | TIMESTAMP    | When crime occurred         |
| crimeType      | VARCHAR(100) | Primary crime category      |

### StreetSegmentRisk Table

| Column            | Type   | Description                  |
| ----------------- | ------ | ---------------------------- |
| segmentId         | INT    | Unique segment ID (PK)       |
| startLat/startLon | DOUBLE | Segment start coordinates    |
| endLat/endLon     | DOUBLE | Segment end coordinates      |
| riskScore         | DOUBLE | Calculated risk score (0-10) |
| crimeCount        | INT    | Number of crimes in segment  |

---

## 🎨 UI Features

### Design Principles

- **Purple-Blue Theme**: Consistent brand identity
- **Safety-First UX**: Clear visual hierarchy for risk levels
- **Modern Aesthetics**: Glassmorphism, gradients, and smooth animations
- **Accessibility**: High contrast, readable fonts, clear labels

### Interactive Elements

- **Floating ETL Button**: 3D button with hover effects
- **Modal Dialogs**: Transparent backdrop with blur effects
- **Input Fields**: Subtle shadows and focus states
- **Route Cards**: Expandable with risk details and navigation steps

---

## 🔒 Security Considerations

- **Input Validation**: All user inputs are sanitized
- **SQL Injection Prevention**: Parameterized queries throughout
- **XSS Protection**: Proper escaping of user-generated content
- **CORS Configuration**: Controlled cross-origin access

---

## 🧪 Testing

### Manual Testing

1. Start the application
2. Open browser to `http://localhost:9090`
3. Test route planning:
   - Enter origin location in top search bar
   - Enter destination in sidebar input
   - Verify routes appear with risk scores
4. Test crime filters:
   - Change distance and time filters
   - Verify crime markers update on map
5. Test ETL upload:
   - Click floating `+` button
   - Select data type
   - Upload CSV file
   - Verify success statistics

---

## 📝 Data Sources

- **SPD Crime Data**: Seattle Police Department historical crime reports
- **Real-Time 911**: Seattle Fire Department emergency call data
- **Street Segments**: Road network data with geospatial coordinates

---

## 🤝 Contributing

Contributions are welcome! Please follow these steps:

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

---

## 📜 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

---

## 👥 Authors

- **SafePath Team** - _Initial work_ - CS5200 Database Management Project

---

## 🙏 Acknowledgments

- Seattle Police Department for crime data
- Seattle Fire Department for 911 incident data
- Google Maps Platform for mapping services
- Northeastern University CS5200 course staff

---

## 📞 Support

For issues, questions, or suggestions:

- Open an issue on GitHub
- Contact the development team

---

## 🗺️ Roadmap

### Version 2.0 (Planned)

- [ ] User authentication and personalized routes
- [ ] Mobile application (iOS/Android)
- [ ] Machine learning-based risk prediction
- [ ] Multi-city support beyond Seattle
- [ ] Social features (share routes, safety tips)
- [ ] Real-time incident notifications
