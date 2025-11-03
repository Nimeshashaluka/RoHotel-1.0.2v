package Model;

import java.sql.*;
import java.text.DecimalFormat;
import java.util.*;
import Model.InvoiceItemBean; // adjust import if InvoiceItemBean is in same file remove import
import com.sun.source.tree.CaseTree;
import src.UI.Cashier.CashierDashboard;

public class InvoicePrinter {

    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00");

    public void printInvoice(int invoiceId) {
        try {
            // 1) HEADER (single row)
            Map<String, Object> H = fetchHeader(invoiceId);
            if (H.isEmpty()) {
                System.out.println("No invoice found for id: " + invoiceId);
                return;
            }

            // fetch detail sources (unchanged queries)
            List<Map<String, Object>> rooms = fetchRooms(invoiceId);
            List<Map<String, Object>> foods = fetchFoods(invoiceId);
            Map<String, Object> service = fetchService(invoiceId);
            List<Map<String, Object>> payments = fetchPayments(invoiceId);

            // Build unified ordered item list (ROOM -> FOOD -> SERVICE)
            List<InvoiceItemBean> items = buildInvoiceItems(rooms, foods, service);

            // Compute subtotal from unified list
            double subTotal = items.stream()
                    .mapToDouble(i -> i.getLineTotal())
                    .sum();

            // Decide service charge application
            String paymentStatus = (String) H.getOrDefault("payment_status", "N/A");
            boolean applyService = equalsIgnoreCase(paymentStatus, "Paid") || equalsIgnoreCase(paymentStatus, "Full");
            double serviceCharge = applyService ? subTotal * 0.10 : 0.0;

            // Optionally append service charge as a detail line (set to true if you want it in details)
            boolean appendServiceChargeRow = false;
            if (appendServiceChargeRow && serviceCharge > 0) {
                items.add(new InvoiceItemBean("CHARGE", "Service Charge (10%)", "", 1, serviceCharge, serviceCharge, null));
            }

            // If invoice_total present in header prefer it
            double computedTotal = subTotal + serviceCharge;
            Double invoiceTotal = (H.get("invoice_total") != null)
                    ? ((Number) H.get("invoice_total")).doubleValue()
                    : computedTotal;

            double totalPaid = payments.stream()
                    .mapToDouble(p -> ((Number) p.get("amount")).doubleValue())
                    .sum();

            double balanceDue = invoiceTotal - totalPaid;

            // Print header (same as before)
            String invoiceNo = (String) H.getOrDefault("invoice_no", "N/A");
            String genDate = (String) H.getOrDefault("generated_date", "N/A");

            System.out.println("===============================================================");
            System.out.println("                    HOTEL PARADISE STAY                        ");
            System.out.println("                123 Beach Road, Colombo, Sri Lanka             ");
            System.out.println("           Tel: +94 11 234 5678 | Email: info@hotelparadise.lk ");
            System.out.println("===============================================================\n");

            if (equalsIgnoreCase(paymentStatus, "Advance")) {
                System.out.println("***********************  ADVANCE INVOICE  *********************\n");
            }

            System.out.println("INVOICE NO     : " + invoiceNo);
            System.out.println("DATE           : " + genDate);
            System.out.println("PAYMENT STATUS : " + paymentStatus);
            System.out.println("--------------------------------------------------------------\n");

            // Customer
            System.out.println("CUSTOMER DETAILS");
            System.out.println("--------------------------------------------------------------");
            System.out.println("Customer ID : " + H.getOrDefault("customer_code", "N/A"));
            System.out.println("Name        : " + nz((String) H.get("full_name")));
            System.out.println("NIC         : " + nz((String) H.get("nic")));
            System.out.println("Phone       : " + nz((String) H.get("phone")));
            System.out.println("Email       : " + nz((String) H.get("email")));
            System.out.println("Address     : " + nz((String) H.get("address")));
            System.out.println("\n--------------------------------------------------------------");

            // Unified Items
            if (!items.isEmpty()) {
                System.out.println("ITEMS");
                System.out.println("--------------------------------------------------------------");
                System.out.printf("%-8s %-30s %-28s %-6s %-12s%n", "| TYPE", "TITLE", "DESCRIPTION", "QTY", "LINE TOTAL");
                System.out.println("--------------------------------------------------------------");
                for (InvoiceItemBean it : items) {
                    // truncate long description/title safely for console layout
                    String title = safePad(it.getTitle(), 30);
                    String desc = safePad(it.getDescription(), 28);
                    System.out.printf("%-8s %-30s %-28s %-6s %-12s%n",
                            "|" + it.getType(),
                            title,
                            desc,
                            (it.getQty() == (long) it.getQty()) ? String.valueOf((long) it.getQty()) : String.valueOf(it.getQty()),
                            MONEY.format(it.getLineTotal()));
                }
                System.out.println("--------------------------------------------------------------");
                System.out.println("SUBTOTAL:                                     " + MONEY.format(subTotal));
                if (!appendServiceChargeRow) {
                    System.out.println("SERVICE CHARGE (10% if applicable):            " + MONEY.format(serviceCharge));
                }
                System.out.println("--------------------------------------------------------------\n");
            } else {
                System.out.println("No items on invoice.\n");
            }

            // Summary
            System.out.println("INVOICE SUMMARY");
            System.out.println("--------------------------------------------------------------");
            System.out.println("Subtotal:                             " + MONEY.format(subTotal));
            System.out.println("Service Charge:                       " + MONEY.format(serviceCharge));
            System.out.println("--------------------------------------------------------------");
            System.out.println("TOTAL INVOICE:                        " + MONEY.format(invoiceTotal));
            System.out.println("Total Paid:                           (" + MONEY.format(totalPaid) + ")");
            System.out.println("--------------------------------------------------------------");
            System.out.println("BALANCE DUE:                          " + MONEY.format(balanceDue));
            System.out.println("--------------------------------------------------------------\n");

            // Payments (same as before)
            if (!payments.isEmpty()) {
                System.out.println("PAYMENT DETAILS");
                System.out.println("--------------------------------------------------------------");
                System.out.printf("%-21s %-11s %-12s %-20s%n", "| DATE", "AMOUNT", "STATUS", "REMARKS");
                System.out.println("--------------------------------------------------------------");
                for (Map<String, Object> p : payments) {
                    System.out.printf("%-21s %-11s %-12s %-20s%n",
                            "|" + p.get("payment_date"),
                            MONEY.format(p.get("amount")),
                            "Completed",
                            nz((String) p.get("remarks")));
                }
                System.out.println("--------------------------------------------------------------\n");
            }

            // Footer (same)
            System.out.println("NOTES:");
            System.out.println("--------------------------------------------------------------");
            if (equalsIgnoreCase(paymentStatus, "Advance")) {
                System.out.println("This is an Advance Invoice. Final charges will be shown on the Final Invoice.");
            } else {
                System.out.println("Thank you for staying with Hotel Paradise Stay.");
                System.out.println("Please settle your outstanding balance before checkout.");
            }
            System.out.println("For assistance, contact the front desk at +94 11 234 5678.");
            System.out.println("--------------------------------------------------------------\n");

            System.out.println("AUTHORIZED SIGNATURE:");
            System.out.println("..............................................................");
            System.out.println("Manager / Cashier\n");

            System.out.println("===============================================================");
            System.out.println("                   *** END OF INVOICE ***                       ");
            System.out.println("===============================================================");

            resetInvoiceUIAndState();

        } catch (SQLException e) {
            e.printStackTrace();
            System.err.println("❌ Error printing invoice: " + e.getMessage());
        }
    }

    // Build unified ordered items list (ROOM -> FOOD -> SERVICE)
    private List<InvoiceItemBean> buildInvoiceItems(List<Map<String, Object>> rooms,
            List<Map<String, Object>> foods,
            Map<String, Object> service) {
        List<InvoiceItemBean> items = new ArrayList<>();

        // 1) rooms
        for (Map<String, Object> r : rooms) {
            String roomName = nz((String) r.get("room_name"));
            String roomType = nz((String) r.get("room_type"));
            double rate = ((Number) r.get("rate_day")).doubleValue();
            double days = ((Number) r.get("days")).doubleValue();
            double line = ((Number) r.get("line_total")).doubleValue();
            String title = roomType + " - " + roomName;
            String desc = "Room No: " + roomName;
            Integer lineId = r.get("id") instanceof Number ? ((Number) r.get("id")).intValue() : null;
            items.add(new InvoiceItemBean("ROOM", title, desc, days, rate, line, lineId));
        }

        // 2) foods
        for (Map<String, Object> f : foods) {
            String item = nz((String) f.get("item"));
            String desc = nz((String) f.get("description"));
            double qty = ((Number) f.get("quantity")).doubleValue();
            double unit = ((Number) f.get("unit_price")).doubleValue();
            double line = ((Number) f.get("total_price")).doubleValue();
            Integer lineId = f.get("item_id") instanceof Number ? ((Number) f.get("item_id")).intValue() : null;
            items.add(new InvoiceItemBean("FOOD", item, desc, qty, unit, line, lineId));
        }

        // 3) service
        if (service != null && !service.isEmpty() && service.get("service_total") != null) {
            String sname = nz((String) service.get("service_name"));
            String hours = String.valueOf(service.getOrDefault("hours", "-"));
            String persons = String.valueOf(service.getOrDefault("persons", "-"));
            double total = ((Number) service.get("service_total")).doubleValue();
            double qty = 1;
            double unit = total / Math.max(1, (long) qty);
            String desc = "Hours: " + hours + " Persons: " + persons;
            Integer lineId = service.get("id") instanceof Number ? ((Number) service.get("id")).intValue() : null;
            items.add(new InvoiceItemBean("SERVICE", sname, desc, qty, unit, total, lineId));
        }

        // final sort if you need deterministic order (rooms -> foods -> services)
        items.sort(Comparator.comparingInt((InvoiceItemBean it) -> {
            switch (it.getType()) {
                case "ROOM":
                    return 1;
                case "FOOD":
                    return 2;
                case "SERVICE":
                    return 3;
                case "CHARGE":
                    return 4;
                default:
                    return 99;
            }
        }).thenComparing(it -> it.getLineId() == null ? Integer.MAX_VALUE : it.getLineId()));

        return items;
    }

    // --------------------- DATA FETCHERS (unchanged) ---------------------
    private static Map<String, Object> fetchHeader(int invoiceId) throws SQLException {
        String sql
                = "SELECT i.invoice_no, i.generated_date, i.total_amount AS invoice_total, "
                + "       ps.payment_status, "
                + "       c.customer_id, c.full_name, c.nic, c.phone, c.email, c.address, "
                + "       rr.rent_start, rr.rent_end, rr.duration_days "
                + "FROM invoices i "
                + "JOIN customers c ON c.customer_id = i.customer_id "
                + "LEFT JOIN payment_status ps ON ps.id = i.payment_status_id "
                + "LEFT JOIN room_rent rr ON rr.rent_id = i.room_rent_id "
                + "WHERE i.invoice_id = ? "
                + "LIMIT 1";

        List<Object> p = List.of(invoiceId);
        ResultSet rs = MySQL.executeSelect(sql, p);

        Map<String, Object> H = new HashMap<>();
        if (rs.next()) {
            H.put("invoice_no", nz(rs.getString("invoice_no")));
            Timestamp ts = rs.getTimestamp("generated_date");
            H.put("generated_date", ts != null ? ts.toString().split(" ")[0] : "N/A");
            if (rs.getObject("invoice_total") != null) {
                H.put("invoice_total", rs.getDouble("invoice_total"));
            }

            H.put("payment_status", nz(rs.getString("payment_status")));

            Integer cid = rs.getObject("customer_id", Integer.class);
            H.put("customer_code", (cid != null) ? "CUST-" + String.format("%03d", cid) : "N/A");
            H.put("full_name", rs.getString("full_name"));
            H.put("nic", rs.getString("nic"));
            H.put("phone", rs.getString("phone"));
            H.put("email", rs.getString("email"));
            H.put("address", rs.getString("address"));

//            Date rsd = (Date) rs.getDate("rent_start");
//            Date red = rs.getDate("rent_end");
            H.put("rent_start", rs.getDate("rent_start") != null ? rs.getDate("rent_start").toString() : null);
            H.put("rent_end", rs.getDate("rent_end") != null ? rs.getDate("rent_end").toString() : null);
            Integer d = rs.getObject("duration_days", Integer.class);
            H.put("duration_days", d);
        }
        try {
            rs.close();
        } catch (Exception ignore) {
        }
        return H;
    }

    private static List<Map<String, Object>> fetchRooms(int invoiceId) throws SQLException {
        String sql
                = "SELECT r.room_name, rt.type_name AS room_type, rt.base_price AS rate_day, "
                + "       COALESCE(rr.duration_days, 1) AS days, "
                + "       (rt.base_price * COALESCE(rr.duration_days,1) * COALESCE(rri.qty,1)) AS line_total "
                + "FROM invoices i "
                + "JOIN room_rent rr ON rr.rent_id = i.room_rent_id "
                + "JOIN room_rent_items rri ON rri.room_rent_rent_id = rr.rent_id "
                + "JOIN rooms r ON r.room_id = rri.rooms_room_id "
                + "JOIN room_types rt ON rt.type_id = r.type_id "
                + "WHERE i.invoice_id = ? "
                + "ORDER BY rri.id";

        ResultSet rs = MySQL.executeSelect(sql, List.of(invoiceId));
        List<Map<String, Object>> list = new ArrayList<>();
        while (rs.next()) {
            Map<String, Object> row = new HashMap<>();
            row.put("room_name", nz(rs.getString("room_name")));
            row.put("room_type", nz(rs.getString("room_type")));
            row.put("rate_day", rs.getDouble("rate_day"));
            row.put("days", rs.getInt("days"));
            row.put("line_total", rs.getDouble("line_total"));
            // optionally include id if rri.id selected in query (not present now)
            list.add(row);
        }
        try {
            rs.close();
        } catch (Exception ignore) {
        }
        return list;
    }

    private static List<Map<String, Object>> fetchFoods(int invoiceId) throws SQLException {
        String sql
                = "SELECT COALESCE(f.food_name, 'Item') AS item, "
                + "       COALESCE(ii.description, CONCAT(f.food_name, ' (', fv.variant_name, ')')) AS description, "
                + "       ii.quantity, ii.unit_price, ii.total_price "
                + "FROM invoice_items ii "
                + "LEFT JOIN food_variants fv ON fv.variant_id = ii.food_variant_id "
                + "LEFT JOIN foods f ON f.food_id = fv.food_id "
                + "WHERE ii.invoice_id = ? "
                + "ORDER BY ii.item_id";

        ResultSet rs = MySQL.executeSelect(sql, List.of(invoiceId));
        List<Map<String, Object>> list = new ArrayList<>();
        while (rs.next()) {
            Map<String, Object> row = new HashMap<>();
            row.put("item", nz(rs.getString("item")));
            row.put("description", nz(rs.getString("description")));
            row.put("quantity", rs.getInt("quantity"));
            row.put("unit_price", rs.getDouble("unit_price"));
            row.put("total_price", rs.getDouble("total_price"));
            // optionally include item_id if needed by buildInvoiceItems
            list.add(row);
        }
        try {
            rs.close();
        } catch (Exception ignore) {
        }
        return list;
    }

    private static Map<String, Object> fetchService(int invoiceId) throws SQLException {
        String sql
                = "SELECT s.service_name, sb.hours, sb.persons, sb.total AS service_total "
                + "FROM invoices i "
                + "JOIN service_bookings sb ON sb.id = i.service_bookings_id "
                + "JOIN services s ON s.service_id = sb.services_service_id "
                + "WHERE i.invoice_id = ? "
                + "LIMIT 1";

        ResultSet rs = MySQL.executeSelect(sql, List.of(invoiceId));
        Map<String, Object> row = new HashMap<>();
        if (rs.next()) {
            row.put("service_name", nz(rs.getString("service_name")));
            row.put("hours", rs.getObject("hours") == null ? "-" : String.valueOf(rs.getDouble("hours")));
            row.put("persons", rs.getObject("persons") == null ? "-" : String.valueOf(rs.getInt("persons")));
            row.put("service_total", rs.getDouble("service_total"));
        }
        try {
            rs.close();
        } catch (Exception ignore) {
        }
        return row;
    }

    private static List<Map<String, Object>> fetchPayments(int invoiceId) throws SQLException {
        String sql
                = "SELECT payment_date, amount, COALESCE(remarks, 'Paid') AS remarks "
                + "FROM payments "
                + "WHERE invoices_invoice_id = ? "
                + "ORDER BY payment_date";

        ResultSet rs = MySQL.executeSelect(sql, List.of(invoiceId));
        List<Map<String, Object>> list = new ArrayList<>();
        while (rs.next()) {
            Map<String, Object> row = new HashMap<>();
            Timestamp ts = rs.getTimestamp("payment_date");
            row.put("payment_date", ts != null ? ts.toString() : "N/A");
            row.put("amount", rs.getDouble("amount"));
            row.put("remarks", nz(rs.getString("remarks")));
            list.add(row);
        }
        try {
            rs.close();
        } catch (Exception ignore) {
        }
        return list;
    }

    // ------------------------------ helpers ------------------------------
    private static String nz(String s) {
        return (s == null || s.trim().isEmpty()) ? "N/A" : s;
    }

    private static boolean equalsIgnoreCase(String a, String b) {
        return a != null && b != null && a.equalsIgnoreCase(b);
    }

    private static String safePad(String s, int maxLen) {
        if (s == null) {
            return "";
        }
        if (s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen - 3) + "...";
    }

    private void resetInvoiceUIAndState() {
        
    }

}
