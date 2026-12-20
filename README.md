# Employee Payroll Management System
Java micro-project: HTML + CSS + Core Java (built-in HttpServer, ArrayList).

## Run locally
    javac -encoding UTF-8 Main.java
    java Main
Open http://localhost:8080  (set PORT=9000 to change the port)

## Deploy (Render, free, uses the included Dockerfile)
1. Push this folder to a GitHub repository.
2. render.com > New > Web Service > connect the repo.
3. Language: Docker (Render detects the Dockerfile). Instance type: Free. Deploy.
4. Open the https://<name>.onrender.com URL.
Note: data is stored in memory, so it resets when the server restarts or sleeps.
