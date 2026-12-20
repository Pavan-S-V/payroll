import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

// ---------------------------------------------------------------
// Employee class: stores one employee's data and does the salary maths
// ---------------------------------------------------------------
class Employee {
    String id;
    String name;
    String designation;
    double basic;
    double allowance;
    double deduction;

    Employee(String id, String name, String designation,
             double basic, double allowance, double deduction) {
        this.id = id;
        this.name = name;
        this.designation = designation;
        this.basic = basic;
        this.allowance = allowance;
        this.deduction = deduction;
    }

    // Gross Salary = Basic Salary + Allowance
    double grossSalary() {
        return basic + allowance;
    }

    // Net Salary = Gross Salary - Deduction
    double netSalary() {
        return grossSalary() - deduction;
    }
}

// ---------------------------------------------------------------
// Main class: employee list (ArrayList) + simple web server
// ---------------------------------------------------------------
public class Main {

    // All employee records are kept in this ArrayList (in memory)
    static ArrayList<Employee> employees = new ArrayList<>();
    static int nextNumber = 1;

    // ---------- Backend logic ----------

    // Creates a new employee with an automatic ID and stores it
    static synchronized void addEmployee(String name, String designation,
                                         double basic, double allowance, double deduction) {
        String id = String.format("EMP%03d", nextNumber++);
        employees.add(new Employee(id, name, designation, basic, allowance, deduction));
    }

    // Returns all employees
    static synchronized ArrayList<Employee> viewEmployees() {
        return new ArrayList<>(employees);
    }

    // Finds an employee by ID (returns null if not found)
    static synchronized Employee find(String id) {
        for (Employee e : employees) {
            if (e.id.equals(id)) {
                return e;
            }
        }
        return null;
    }

    // Total monthly payroll = sum of every employee's net salary
    static synchronized double calculatePayroll() {
        double total = 0;
        for (Employee e : employees) {
            total += e.netSalary();
        }
        return total;
    }

    // Deletes an employee by ID
    static synchronized boolean deleteEmployee(String id) {
        Employee e = find(id);
        if (e == null) {
            return false;
        }
        employees.remove(e);
        return true;
    }

    // ---------- Helpers ----------

    // Formats a number as Indian Rupees with lakh/crore grouping, e.g. ₹1,25,000
    static String rupees(double amount) {
        String text = String.format(Locale.US, "%.2f", amount);
        String whole = text.substring(0, text.indexOf('.'));
        String paise = text.substring(text.indexOf('.') + 1);
        // last 3 digits stay together, the rest are grouped in pairs
        String result = whole;
        if (whole.length() > 3) {
            String last3 = whole.substring(whole.length() - 3);
            String rest = whole.substring(0, whole.length() - 3);
            StringBuilder sb = new StringBuilder();
            while (rest.length() > 2) {
                sb.insert(0, "," + rest.substring(rest.length() - 2));
                rest = rest.substring(0, rest.length() - 2);
            }
            result = rest + sb + "," + last3;
        }
        return "\u20B9" + result + (paise.equals("00") ? "" : "." + paise);
    }

    // Stops user text from being treated as HTML
    static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    // Reads form data sent by the browser (name=value&name2=value2)
    static Map<String, String> parseForm(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null || body.isEmpty()) {
            return map;
        }
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=", 2);
            String key = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String value = kv.length > 1 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
            map.put(key, value);
        }
        return map;
    }

    static void send(HttpExchange ex, int code, String contentType, byte[] data) throws IOException {
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.sendResponseHeaders(code, data.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(data);
        }
    }

    static void sendHtml(HttpExchange ex, String html) throws IOException {
        send(ex, 200, "text/html; charset=UTF-8", html.getBytes(StandardCharsets.UTF_8));
    }

    static void redirect(HttpExchange ex, String where) throws IOException {
        ex.getResponseHeaders().set("Location", where);
        ex.sendResponseHeaders(303, -1);
        ex.close();
    }

    // ---------- HTML pages ----------

    static String page(String active, String content) {
        return "<!DOCTYPE html><html lang=\"en\"><head>"
                + "<meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>Employee Payroll Management System</title>"
                + "<link rel=\"stylesheet\" href=\"/style.css\"></head><body>"
                + "<header><h1>Employee Payroll Management System</h1>"
                + "<nav>"
                + link("/", "Dashboard", active.equals("home"))
                + link("/add", "Add Employee", active.equals("add"))
                + link("/employees", "View Employees", active.equals("view"))
                + "</nav></header><main>" + content + "</main>"
                + "<footer>Employee Payroll Management System - Java Micro Project</footer>"
                + "</body></html>";
    }

    static String link(String href, String text, boolean active) {
        return "<a href=\"" + href + "\"" + (active ? " class=\"active\"" : "") + ">" + text + "</a>";
    }

    static String dashboardPage() {
        int count = viewEmployees().size();
        return page("home",
                "<h2>Dashboard</h2><div class=\"cards\">"
                + "<div class=\"card\"><h3>Total Employees</h3><p class=\"big\">" + count + "</p></div>"
                + "<div class=\"card\"><h3>Total Monthly Payroll</h3><p class=\"big\">" + rupees(calculatePayroll()) + "</p></div>"
                + "<div class=\"card\"><h3>Salary Calculation Formula</h3>"
                + "<p class=\"formula\">Gross Salary = Basic Salary + Allowance</p>"
                + "<p class=\"formula\">Net Salary = Gross Salary - Deduction</p></div>"
                + "</div>");
    }

    static String addPage(String error, Map<String, String> v) {
        String msg = error == null ? "" : "<div class=\"error\">" + esc(error) + "</div>";
        return page("add",
                "<h2>Add Employee</h2>" + msg
                + "<form method=\"post\" action=\"/add\" class=\"form\">"
                + "<label>Employee ID</label>"
                + "<input type=\"text\" value=\"" + String.format("EMP%03d", nextNumber) + " (automatic)\" disabled>"
                + "<label>Employee Name</label>"
                + "<input type=\"text\" name=\"name\" maxlength=\"60\" required value=\"" + esc(v.getOrDefault("name", "")) + "\">"
                + "<label>Designation</label>"
                + "<input type=\"text\" name=\"designation\" maxlength=\"60\" required value=\"" + esc(v.getOrDefault("designation", "")) + "\">"
                + "<label>Basic Salary (\u20B9)</label>"
                + "<input type=\"number\" name=\"basic\" min=\"0\" step=\"0.01\" required value=\"" + esc(v.getOrDefault("basic", "")) + "\">"
                + "<label>Allowance (\u20B9)</label>"
                + "<input type=\"number\" name=\"allowance\" min=\"0\" step=\"0.01\" required value=\"" + esc(v.getOrDefault("allowance", "")) + "\">"
                + "<label>Deduction (\u20B9)</label>"
                + "<input type=\"number\" name=\"deduction\" min=\"0\" step=\"0.01\" required value=\"" + esc(v.getOrDefault("deduction", "")) + "\">"
                + "<button type=\"submit\" class=\"btn\">Add Employee</button>"
                + "</form>");
    }

    static String employeesPage(String notice) {
        StringBuilder rows = new StringBuilder();
        for (Employee e : viewEmployees()) {
            rows.append("<tr>")
                    .append("<td>").append(esc(e.id)).append("</td>")
                    .append("<td>").append(esc(e.name)).append("</td>")
                    .append("<td>").append(esc(e.designation)).append("</td>")
                    .append("<td>").append(rupees(e.basic)).append("</td>")
                    .append("<td>").append(rupees(e.allowance)).append("</td>")
                    .append("<td>").append(rupees(e.grossSalary())).append("</td>")
                    .append("<td>").append(rupees(e.deduction)).append("</td>")
                    .append("<td><b>").append(rupees(e.netSalary())).append("</b></td>")
                    .append("<td><form method=\"post\" action=\"/delete\">")
                    .append("<input type=\"hidden\" name=\"id\" value=\"").append(esc(e.id)).append("\">")
                    .append("<button type=\"submit\" class=\"btn small danger\">Delete</button></form></td>")
                    .append("</tr>");
        }
        if (rows.length() == 0) {
            rows.append("<tr><td colspan=\"9\" class=\"empty\">No employees yet. Click \"Add Employee\" to create one.</td></tr>");
        }
        String msg = notice == null ? "" : "<div class=\"success\">" + esc(notice) + "</div>";
        return page("view",
                "<h2>View Employees</h2>" + msg
                + "<div class=\"table-wrap\"><table><thead><tr>"
                + "<th>Employee ID</th><th>Name</th><th>Designation</th><th>Basic Salary</th>"
                + "<th>Allowance</th><th>Gross Salary</th><th>Deduction</th><th>Net Salary</th><th>Action</th>"
                + "</tr></thead><tbody>" + rows + "</tbody></table></div>");
    }

    // ---------- Validation ----------

    // Returns an error message, or null if everything is valid
    static String validate(Map<String, String> f) {
        String name = f.getOrDefault("name", "").trim();
        String designation = f.getOrDefault("designation", "").trim();
        if (name.isEmpty()) return "Employee name is required.";
        if (designation.isEmpty()) return "Designation is required.";
        if (name.length() > 60 || designation.length() > 60) return "Name and designation must be at most 60 characters.";

        double basic, allowance, deduction;
        try {
            basic = Double.parseDouble(f.getOrDefault("basic", "").trim());
            allowance = Double.parseDouble(f.getOrDefault("allowance", "").trim());
            deduction = Double.parseDouble(f.getOrDefault("deduction", "").trim());
        } catch (NumberFormatException ex) {
            return "Basic salary, allowance and deduction must be valid numbers.";
        }
        if (Double.isNaN(basic) || Double.isInfinite(basic) || Double.isNaN(allowance)
                || Double.isInfinite(allowance) || Double.isNaN(deduction) || Double.isInfinite(deduction)) {
            return "Salary values must be valid numbers.";
        }
        if (basic < 0 || allowance < 0 || deduction < 0) return "Salary values must not be negative.";
        if (basic > 1e9 || allowance > 1e9 || deduction > 1e9) return "Salary values are too large.";
        if (deduction > basic + allowance) return "Deduction must not exceed the gross salary (" + rupees(basic + allowance) + ").";
        return null;
    }

    // ---------- Server ----------

    static String readBody(HttpExchange ex) throws IOException {
        byte[] data = ex.getRequestBody().readNBytes(10000);
        return new String(data, StandardCharsets.UTF_8);
    }

    public static void main(String[] args) throws IOException {
        // Hosting platforms give the port in the PORT environment variable
        String portText = System.getenv("PORT");
        int port = (portText == null || portText.isEmpty()) ? 8080 : Integer.parseInt(portText);

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);

        // Dashboard
        server.createContext("/", ex -> {
            if (!ex.getRequestURI().getPath().equals("/")) {
                send(ex, 404, "text/html; charset=UTF-8",
                        page("", "<h2>404 - Page not found</h2>").getBytes(StandardCharsets.UTF_8));
                return;
            }
            sendHtml(ex, dashboardPage());
        });

        // CSS file
        server.createContext("/style.css", ex -> {
            byte[] css = Files.readAllBytes(Paths.get("public", "style.css"));
            send(ex, 200, "text/css; charset=UTF-8", css);
        });

        // Add employee (form + submit)
        server.createContext("/add", ex -> {
            if (ex.getRequestMethod().equals("POST")) {
                Map<String, String> form = parseForm(readBody(ex));
                String error = validate(form);
                if (error != null) {
                    sendHtml(ex, addPage(error, form));
                    return;
                }
                addEmployee(form.get("name").trim(), form.get("designation").trim(),
                        Double.parseDouble(form.get("basic").trim()),
                        Double.parseDouble(form.get("allowance").trim()),
                        Double.parseDouble(form.get("deduction").trim()));
                redirect(ex, "/employees?added=1");
            } else {
                sendHtml(ex, addPage(null, new HashMap<>()));
            }
        });

        // View employees
        server.createContext("/employees", ex -> {
            String q = ex.getRequestURI().getQuery();
            String notice = null;
            if ("added=1".equals(q)) notice = "Employee added successfully.";
            if ("deleted=1".equals(q)) notice = "Employee deleted successfully.";
            sendHtml(ex, employeesPage(notice));
        });

        // Delete employee
        server.createContext("/delete", ex -> {
            if (ex.getRequestMethod().equals("POST")) {
                deleteEmployee(parseForm(readBody(ex)).getOrDefault("id", ""));
                redirect(ex, "/employees?deleted=1");
            } else {
                redirect(ex, "/employees");
            }
        });

        server.start();
        System.out.println("Server started on port " + port);
    }
}
