/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package src.UI.Cashier;

import Model.InvoiceItemBean;
import Model.InvoicePrinter;
import Model.MySQL;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Image;
import java.awt.event.ActionEvent;
import java.awt.event.ItemEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import src.UI.Admin.*;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import java.sql.ResultSet;
import java.sql.*;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.swing.JFileChooser;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import net.sf.jasperreports.engine.export.JRPdfExporter;
import net.sf.jasperreports.engine.util.JRLoader;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.export.SimplePdfExporterConfiguration;
import net.sf.jasperreports.view.JasperViewer;

/**
 *
 * @author nimes
 */
public class CashierDashboard extends javax.swing.JFrame {

    private int selectedCustomerId = -1;
    private int selectedInvoiceId = -1;
    private double subtotal = 0.0;
    private double additional = 0.0;
    private double advance = 0.0;
    private LocalDate checkInDate = null;
    private LocalDate checkOutDate = null;
    private boolean datesSet = false;
    private InvoicePrinter invoicePrinter;

    public CashierDashboard() {
        initComponents();
        this.setExtendedState(JFrame.MAXIMIZED_BOTH);

        invoicePrinter = new InvoicePrinter();

        loadCategories();
        populateMenuItems("All", "");
        loadRoomTypes();
        setupInvoiceTable();

        loadDashboardStats();

        loadDateRange();

        setupDailySalesTable();
        jButton22.setVisible(false); // Hide Change button initially
        jFormattedTextField1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) {
                updateBalance();
            }
        });
        jTable3.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent evt) {
                if (evt.getClickCount() == 2) {
                    removeItem();
                }
            }
        });
    }

    // <editor-fold defaultstate="collapsed" desc="dashboard">  
    private void loadDashboardStats() {
        try {
            // 1. Today's Sales
            String todaySql = "SELECT COALESCE(SUM(total_amount), 0) AS today_sales FROM invoices WHERE DATE(generated_date) = CURDATE()";
            ResultSet rs = MySQL.executeSelect(todaySql, List.of());
            double todaySales = rs.next() ? rs.getDouble("today_sales") : 0.0;
            jLabel5.setText("Rs. " + String.format("%,.2f", todaySales));
            rs.close();

            // 2. This Month's Sales
            String monthSql = "SELECT COALESCE(SUM(total_amount), 0) AS month_sales FROM invoices WHERE YEAR(generated_date) = YEAR(CURDATE()) AND MONTH(generated_date) = MONTH(CURDATE())";
            rs = MySQL.executeSelect(monthSql, List.of());
            double monthSales = rs.next() ? rs.getDouble("month_sales") : 0.0;
            jLabel17.setText("Rs. " + String.format("%,.2f", monthSales));
            rs.close();

            // 3. Today's Food Orders (from invoice_items)
            String foodSql = """
            SELECT COUNT(*) AS food_count 
            FROM invoice_items ii
            JOIN invoices i ON ii.invoice_id = i.invoice_id
            WHERE ii.item_type = 'Food' 
              AND DATE(i.generated_date) = CURDATE()
            """;
            rs = MySQL.executeSelect(foodSql, List.of());
            int foodCount = rs.next() ? rs.getInt("food_count") : 0;
            jLabel9.setText("Count : " + foodCount);
            rs.close();

            // 4. Today's Room Bookings
            String roomSql = "SELECT COUNT(*) AS room_count FROM room_rent WHERE DATE(rent_start) = CURDATE()";
            rs = MySQL.executeSelect(roomSql, List.of());
            int roomCount = rs.next() ? rs.getInt("room_count") : 0;
            jLabel13.setText("Count : " + roomCount);
            rs.close();

        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(this, "Error loading dashboard: " + e.getMessage(),
                    "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }
    //</editor-fold>

    // <editor-fold defaultstate="collapsed" desc="dailySales">  
    private void setupDailySalesTable() {
        String[] columns = {"Invoice No", "Date", "Customer", "Amount", "Payment Type"};
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        jTable1.setModel(model);
        jTable1.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 14));
        jTable1.setRowHeight(30);
    }

    private void loadDailySales() {
        String searchText = jTextField2.getText().trim();
        String sql = """
        SELECT 
            i.invoice_no,
            DATE(i.generated_date) AS invoice_date,
            c.phone AS customer_name,
            i.total_amount,
            CASE 
                WHEN ps.payment_status LIKE '%Advance%' THEN 'Advance'
                ELSE 'Full Payment'
            END AS payment_type
        FROM invoices i
        LEFT JOIN customers c ON c.customer_id = i.customer_id
        LEFT JOIN payment_status ps ON ps.id = i.payment_status_id
        WHERE DATE(i.generated_date) = CURDATE()
          AND (c.full_name LIKE ? OR c.phone LIKE ? OR ? = '')
        ORDER BY i.generated_date DESC
        """;

        String likeParam = "%" + searchText + "%";
        List<Object> params = Arrays.asList(likeParam, likeParam, searchText.isEmpty() ? "" : likeParam);

        try {
            ResultSet rs = MySQL.executeSelect(sql, params);
            DefaultTableModel model = (DefaultTableModel) jTable1.getModel();
            model.setRowCount(0);
            double total = 0.0;
            int invoiceCount = 0;

            while (rs.next()) {
                String invNo = rs.getString("invoice_no");
                String date = rs.getString("invoice_date");
                String customer = rs.getString("customer_name");
                double amount = rs.getDouble("total_amount");
                String payType = rs.getString("payment_type");

                model.addRow(new Object[]{invNo, date, customer, "Rs " + String.format("%,.2f", amount), payType});
                total += amount;
                invoiceCount++;
            }
            rs.close();

            jLabel44.setText("Rs " + String.format("%,.2f", total));
            jLabel48.setText(String.valueOf(invoiceCount));

        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error loading daily sales: " + e.getMessage(),
                    "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }
    //</editor-fold>

    // <editor-fold defaultstate="collapsed" desc="allInvoice">  
    private void loadDateRange() {
        jComboBox4.removeAllItems();
        jComboBox4.addItem("All");
        jComboBox4.addItem("Today");
        jComboBox4.addItem("This Week");
        jComboBox4.addItem("This Month");
        jComboBox4.addItem("This Year");
        jComboBox4.setSelectedIndex(0);
    }

    private void loadAllInvoices() {
        String search = jTextField3.getText().trim();
        String range = (String) jComboBox4.getSelectedItem();

        String sql = """
        SELECT 
            i.invoice_no,
            DATE(i.generated_date) AS invoice_date,
            c.full_name,
            c.phone,
            c.nic,
            rr.rent_start,
            rr.rent_end,
            i.total_amount
        FROM invoices i
        LEFT JOIN customers c ON i.customer_id = c.customer_id
        LEFT JOIN room_rent rr ON i.room_rent_id = rr.rent_id
        WHERE 1=1
        """;

        List<Object> params = new ArrayList<>();

        // Date range filter
        LocalDate now = LocalDate.now();
        LocalDate start = null, end = null;

        switch (range) {
            case "Today" -> {
                start = now;
                end = now;
            }
            case "This Week" -> {
                start = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                end = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
            }
            case "This Month" -> {
                start = now.withDayOfMonth(1);
                end = now.withDayOfMonth(now.lengthOfMonth());
            }
            case "This Year" -> {
                start = now.withDayOfYear(1);
                end = now.withDayOfYear(now.lengthOfYear());
            }
        }

        if (start != null && end != null) {
            sql += " AND DATE(i.generated_date) BETWEEN ? AND ?";
            params.add(start);
            params.add(end);
        }

        // Search
        if (!search.isEmpty()) {
            sql += " AND (i.invoice_no LIKE ? OR c.full_name LIKE ? OR c.phone LIKE ? OR c.nic LIKE ?)";
            String like = "%" + search + "%";
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }

        sql += " ORDER BY i.generated_date DESC";

        try {
            ResultSet rs = MySQL.executeSelect(sql, params);
            DefaultTableModel model = new DefaultTableModel(
                    new Object[]{"Invoice No", "Date", "Customer", "Rented Period", "Amount"}, 0
            ) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };
            jTable2.setModel(model);

            int count = 0;
            double total = 0.0;

            while (rs.next()) {
                String invNo = rs.getString("invoice_no");
                String date = rs.getString("invoice_date");
                String customer = String.format("%s | %s | %s",
                        nz(rs.getString("full_name")),
                        nz(rs.getString("phone")),
                        nz(rs.getString("nic"))
                );

                String rentPeriod = "N/A";
                Date rentStart = rs.getDate("rent_start");
                Date rentEnd = rs.getDate("rent_end");
                if (rentStart != null && rentEnd != null) {
                    SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
                    rentPeriod = sdf.format(rentStart) + " to " + sdf.format(rentEnd);
                }

                double amount = rs.getDouble("total_amount");

                model.addRow(new Object[]{invNo, date, customer, rentPeriod, "Rs. " + MONEY.format(amount)});
                count++;
                total += amount;
            }

            jLabel78.setText(String.valueOf(count));
            jLabel82.setText("Rs. " + MONEY.format(total));

        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error: " + e.getMessage(), "DB Error", JOptionPane.ERROR_MESSAGE);
        }
    }
//</editor-fold>

    // <editor-fold defaultstate="collapsed" desc="invoice/food order">  
    private void loadCategories() {
        jComboBox3.addItem("All");
        String sql = "SELECT category_name FROM food_categories";
        try {
            ResultSet rs = MySQL.execute(sql);
            while (rs.next()) {
                jComboBox3.addItem(rs.getString("category_name"));
            }
            rs.close();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error loading categories: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }

        // Listener for category selection
        jComboBox3.addItemListener(e -> {
            if (e.getStateChange() == ItemEvent.SELECTED) {
                String selectedCategory = (String) jComboBox3.getSelectedItem();
                String searchText = jTextField5.getText().trim();
                populateMenuItems(selectedCategory, searchText);
            }
        });
    }

    private void populateMenuItems(String categoryFilter, String searchText) {
        // Clear existing content
        jPanel47.removeAll();
        jPanel47.setLayout(new BorderLayout());

        // Show loading spinner
        JLabel loadingLabel = new JLabel("Loading...", SwingConstants.CENTER);
        loadingLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        loadingLabel.setForeground(Color.WHITE);
        jPanel47.add(loadingLabel, BorderLayout.CENTER);
        jPanel47.revalidate();
        jPanel47.repaint();

        // Create scroll pane outside SwingWorker
        final JScrollPane scrollPane = new JScrollPane();
        scrollPane.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setBorder(null); // Remove border to reduce gaps

        // Run query and rendering in a separate thread
        SwingWorker<Void, Void> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                // Create grid panel with 4 columns
                JPanel gridPanel = new JPanel();
                gridPanel.setLayout(new java.awt.GridLayout(0, 4, 10, 10));
                gridPanel.setBackground(new Color(0, 0, 0));
                gridPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10)); // Add small padding

                // Set grid panel as viewport
                scrollPane.setViewportView(gridPanel);

                // SQL query
                String sql = "SELECT f.food_id, f.food_name, fc.category_name, fv.variant_id, fv.variant_name, fv.price "
                        + "FROM foods f "
                        + "LEFT JOIN food_categories fc ON f.category_id = fc.category_id "
                        + "LEFT JOIN food_variants fv ON f.food_id = fv.food_id AND fv.is_default = 1 "
                        + "WHERE f.status = 'Available'";
                List<Object> params = new ArrayList<>();

                if (!categoryFilter.equals("All")) {
                    sql += " AND fc.category_name = ?";
                    params.add(categoryFilter);
                }
                if (!searchText.isEmpty()) {
                    sql += " AND f.food_name LIKE ?";
                    params.add("%" + searchText + "%");
                }

                try {
                    ResultSet rs = MySQL.executeSelect(sql, params);
                    int itemCount = 0;
                    while (rs.next()) {
                        int foodId = rs.getInt("food_id");
                        String foodName = rs.getString("food_name");
                        String categoryName = rs.getString("category_name") != null ? rs.getString("category_name").replaceAll("[^a-zA-Z0-9]", "_") : "Uncategorized";
                        int variantId = rs.getInt("variant_id");
                        String variantName = rs.getString("variant_name") != null ? rs.getString("variant_name") : "Default";
                        double price = rs.getDouble("price");

                        // Item panel fixed size
                        JPanel itemPanel = new JPanel(new BorderLayout());
                        itemPanel.setPreferredSize(new Dimension(200, 250));
                        itemPanel.setMaximumSize(new Dimension(200, 250));
                        itemPanel.setMinimumSize(new Dimension(200, 250));
                        itemPanel.setBackground(Color.GRAY);
                        itemPanel.setBorder(BorderFactory.createLineBorder(Color.GRAY));

                        // Image container (replaces JLayeredPane)
                        JPanel imagePanel = new JPanel(new BorderLayout());
                        imagePanel.setPreferredSize(new Dimension(200, 200));
                        imagePanel.setBackground(Color.WHITE);

// Image label (fills full panel)
                        JLabel imageLabel = new JLabel();
                        imageLabel.setHorizontalAlignment(SwingConstants.CENTER);
                        imageLabel.setVerticalAlignment(SwingConstants.CENTER);

// Load image
                        String basePath = "src/ProductImages/Foods/" + categoryName.replaceAll("[^a-zA-Z0-9]", "_") + "/food_" + foodId + ".png";
                        String imagePath = new File(basePath).exists() ? basePath : "src/ProductImages/Foods/Kottu/logo.jpg";

                        try {
                            BufferedImage img = ImageIO.read(new File(imagePath));
                            if (img != null) {
                                int targetW = 200, targetH = 200;
                                int imgW = img.getWidth();
                                int imgH = img.getHeight();

                                // Keep aspect ratio
                                double scale = Math.min((double) targetW / imgW, (double) targetH / imgH);
                                int newW = (int) (imgW * scale);
                                int newH = (int) (imgH * scale);

                                Image scaledImg = img.getScaledInstance(newW, newH, Image.SCALE_SMOOTH);
                                imageLabel.setIcon(new ImageIcon(scaledImg));
                            } else {
                                imageLabel.setText("No Image");
                                imageLabel.setForeground(Color.WHITE);
                            }
                        } catch (IOException e) {
                            imageLabel.setText("Image Not Found");
                            imageLabel.setForeground(Color.WHITE);
                        }
                        imagePanel.add(imageLabel, BorderLayout.CENTER);

// Title label (overlay full width at bottom)
                        String displayName = "<html><div style='text-align:center; width:180px;'>" + foodName + "</div></html>";
                        JLabel titleLabel = new JLabel(displayName, SwingConstants.CENTER);
                        titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
                        titleLabel.setForeground(Color.WHITE);
                        titleLabel.setBackground(new Color(0, 0, 0, 150));
                        titleLabel.setOpaque(true);
                        titleLabel.setPreferredSize(new Dimension(200, 60));
                        imagePanel.add(titleLabel, BorderLayout.SOUTH);

// Add image panel to item panel
                        itemPanel.add(imagePanel, BorderLayout.CENTER);

// Price button
                        JButton priceButton = new JButton(String.format("Rs. %.2f (%s)", price, variantName));
                        priceButton.setPreferredSize(new Dimension(200, 50));
                        priceButton.setBackground(new Color(0, 153, 51));
                        priceButton.setForeground(Color.WHITE);
                        priceButton.setFont(new Font("Segoe UI", Font.BOLD, 16));
                        priceButton.setFocusPainted(false);
                        priceButton.addActionListener((ActionEvent e) -> addToOrder(foodId, variantId, foodName, variantName, price));
                        itemPanel.add(priceButton, BorderLayout.SOUTH);

                        gridPanel.add(itemPanel);
                        itemCount++;
                    }
                    rs.close();

                    // Add fillers to reach at least 12 items (3 rows)
                    int minItems = 12;
                    int fillerCount = Math.max(0, minItems - itemCount);
                    for (int i = 0; i < fillerCount; i++) {
                        JPanel filler = new JPanel();
                        filler.setPreferredSize(new Dimension(200, 250));
                        filler.setBackground(gridPanel.getBackground());
                        gridPanel.add(filler);
                    }

                    return null;
                } catch (SQLException e) {
                    JOptionPane.showMessageDialog(CashierDashboard.this, "Error loading menu items: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                    return null;
                }
            }

            @Override
            protected void done() {
                // Remove loading and add scrollPane
                jPanel47.removeAll();
                jPanel47.add(scrollPane, BorderLayout.CENTER);
                jPanel47.revalidate();
                jPanel47.repaint();
            }
        };
        worker.execute();
    }

    private void loadRoomTypes() {
        jComboBox2.addItem("Select Room Type");
        String sql = "SELECT type_id, type_name FROM room_types";
        try {
            ResultSet rs = MySQL.execute(sql);
            while (rs.next()) {
                jComboBox2.addItem(rs.getString("type_name") + ":" + rs.getInt("type_id"));
            }
            rs.close();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error loading room types: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void setupInvoiceTable() {
        DefaultTableModel model = new DefaultTableModel(new String[]{"Item Type", "Description", "Qty", "Unit Price", "Total", "VariantId"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false; // Make table non-editable
            }
        };
        jTable3.setModel(model);
        // Hide the VariantId column if not needed in UI
        jTable3.getColumnModel().getColumn(5).setMinWidth(0);
        jTable3.getColumnModel().getColumn(5).setMaxWidth(0);
        jTable3.getColumnModel().getColumn(5).setWidth(0);
    }

    //</editor-fold>
    //
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        jPanel1 = new javax.swing.JPanel();
        jPanel2 = new javax.swing.JPanel();
        jButton2 = new javax.swing.JButton();
        jButton1 = new javax.swing.JButton();
        jButton4 = new javax.swing.JButton();
        jButton6 = new javax.swing.JButton();
        jPanel3 = new javax.swing.JPanel();
        jLabel1 = new javax.swing.JLabel();
        jLabel2 = new javax.swing.JLabel();
        jLabel3 = new javax.swing.JLabel();
        jLabel51 = new javax.swing.JLabel();
        jLabel52 = new javax.swing.JLabel();
        jPanel4 = new javax.swing.JPanel();
        jTabbedPane1 = new javax.swing.JTabbedPane();
        jPanel5 = new javax.swing.JPanel();
        jPanel11 = new javax.swing.JPanel();
        jPanel15 = new javax.swing.JPanel();
        jPanel23 = new javax.swing.JPanel();
        jLabel4 = new javax.swing.JLabel();
        jLabel5 = new javax.swing.JLabel();
        jLabel6 = new javax.swing.JLabel();
        jLabel7 = new javax.swing.JLabel();
        jPanel18 = new javax.swing.JPanel();
        jPanel20 = new javax.swing.JPanel();
        jLabel16 = new javax.swing.JLabel();
        jLabel17 = new javax.swing.JLabel();
        jLabel18 = new javax.swing.JLabel();
        jLabel19 = new javax.swing.JLabel();
        jPanel16 = new javax.swing.JPanel();
        jPanel22 = new javax.swing.JPanel();
        jLabel8 = new javax.swing.JLabel();
        jLabel9 = new javax.swing.JLabel();
        jLabel10 = new javax.swing.JLabel();
        jLabel11 = new javax.swing.JLabel();
        jPanel17 = new javax.swing.JPanel();
        jPanel21 = new javax.swing.JPanel();
        jLabel12 = new javax.swing.JLabel();
        jLabel13 = new javax.swing.JLabel();
        jLabel14 = new javax.swing.JLabel();
        jLabel15 = new javax.swing.JLabel();
        jPanel12 = new javax.swing.JPanel();
        jPanel13 = new javax.swing.JPanel();
        jLabel20 = new javax.swing.JLabel();
        jLabel21 = new javax.swing.JLabel();
        jButton9 = new javax.swing.JButton();
        jLabel55 = new javax.swing.JLabel();
        jPanel14 = new javax.swing.JPanel();
        jLabel53 = new javax.swing.JLabel();
        jLabel54 = new javax.swing.JLabel();
        jButton17 = new javax.swing.JButton();
        jLabel56 = new javax.swing.JLabel();
        jPanel7 = new javax.swing.JPanel();
        jPanel25 = new javax.swing.JPanel();
        jLabel26 = new javax.swing.JLabel();
        jTextField3 = new javax.swing.JTextField();
        jButton10 = new javax.swing.JButton();
        jComboBox4 = new javax.swing.JComboBox<>();
        jLabel49 = new javax.swing.JLabel();
        jPanel26 = new javax.swing.JPanel();
        jPanel29 = new javax.swing.JPanel();
        jScrollPane2 = new javax.swing.JScrollPane();
        jTable2 = new javax.swing.JTable();
        jLabel50 = new javax.swing.JLabel();
        jLabel78 = new javax.swing.JLabel();
        jLabel81 = new javax.swing.JLabel();
        jLabel82 = new javax.swing.JLabel();
        jPanel9 = new javax.swing.JPanel();
        jPanel35 = new javax.swing.JPanel();
        jPanel50 = new javax.swing.JPanel();
        jLabel65 = new javax.swing.JLabel();
        jTextField2 = new javax.swing.JTextField();
        jButton12 = new javax.swing.JButton();
        jPanel36 = new javax.swing.JPanel();
        jScrollPane1 = new javax.swing.JScrollPane();
        jTable1 = new javax.swing.JTable();
        jPanel37 = new javax.swing.JPanel();
        jLabel43 = new javax.swing.JLabel();
        jLabel44 = new javax.swing.JLabel();
        jLabel47 = new javax.swing.JLabel();
        jLabel48 = new javax.swing.JLabel();
        jPanel6 = new javax.swing.JPanel();
        jPanel10 = new javax.swing.JPanel();
        jPanel44 = new javax.swing.JPanel();
        jPanel46 = new javax.swing.JPanel();
        jLabel64 = new javax.swing.JLabel();
        jPanel47 = new javax.swing.JPanel();
        jPanel51 = new javax.swing.JPanel();
        jPanel52 = new javax.swing.JPanel();
        jTextField5 = new javax.swing.JTextField();
        jButton16 = new javax.swing.JButton();
        jLabel67 = new javax.swing.JLabel();
        jComboBox3 = new javax.swing.JComboBox<>();
        jPanel43 = new javax.swing.JPanel();
        jPanel45 = new javax.swing.JPanel();
        jLabel66 = new javax.swing.JLabel();
        jComboBox2 = new javax.swing.JComboBox<>();
        jLabel69 = new javax.swing.JLabel();
        jLabel70 = new javax.swing.JLabel();
        jLabel71 = new javax.swing.JLabel();
        jSpinner1 = new javax.swing.JSpinner();
        jButton8 = new javax.swing.JButton();
        jPanel31 = new javax.swing.JPanel();
        jLabel73 = new javax.swing.JLabel();
        jLabel68 = new javax.swing.JLabel();
        jSpinner2 = new javax.swing.JSpinner();
        jSpinner3 = new javax.swing.JSpinner();
        jLabel74 = new javax.swing.JLabel();
        jButton18 = new javax.swing.JButton();
        jPanel30 = new javax.swing.JPanel();
        jLabel72 = new javax.swing.JLabel();
        datePicker3 = new com.github.lgooddatepicker.components.DatePicker();
        jLabel45 = new javax.swing.JLabel();
        jLabel46 = new javax.swing.JLabel();
        datePicker4 = new com.github.lgooddatepicker.components.DatePicker();
        jButton20 = new javax.swing.JButton();
        jButton22 = new javax.swing.JButton();
        jPanel40 = new javax.swing.JPanel();
        jPanel19 = new javax.swing.JPanel();
        jPanel41 = new javax.swing.JPanel();
        jLabel63 = new javax.swing.JLabel();
        jButton19 = new javax.swing.JButton();
        jButton21 = new javax.swing.JButton();
        jPanel42 = new javax.swing.JPanel();
        jLabel75 = new javax.swing.JLabel();
        jScrollPane3 = new javax.swing.JScrollPane();
        jTable3 = new javax.swing.JTable();
        jLabel77 = new javax.swing.JLabel();
        jLabel79 = new javax.swing.JLabel();
        jLabel80 = new javax.swing.JLabel();
        jPanel24 = new javax.swing.JPanel();
        jButton5 = new javax.swing.JButton();
        jButton7 = new javax.swing.JButton();
        jLabel22 = new javax.swing.JLabel();
        jLabel23 = new javax.swing.JLabel();
        jLabel24 = new javax.swing.JLabel();
        jLabel25 = new javax.swing.JLabel();
        jLabel57 = new javax.swing.JLabel();
        jLabel58 = new javax.swing.JLabel();
        jLabel60 = new javax.swing.JLabel();
        jLabel61 = new javax.swing.JLabel();
        jLabel62 = new javax.swing.JLabel();
        jFormattedTextField1 = new javax.swing.JFormattedTextField();
        jLabel59 = new javax.swing.JLabel();
        jLabel76 = new javax.swing.JLabel();
        jButton23 = new javax.swing.JButton();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setUndecorated(true);

        jPanel1.setBackground(new java.awt.Color(204, 0, 0));
        jPanel1.setLayout(new java.awt.BorderLayout());

        jPanel2.setBackground(new java.awt.Color(0, 0, 0));
        jPanel2.setBorder(javax.swing.BorderFactory.createEmptyBorder(30, 25, 30, 25));
        jPanel2.setPreferredSize(new java.awt.Dimension(300, 635));
        jPanel2.setLayout(new java.awt.GridLayout(9, 0, 30, 30));

        jButton2.setText("Dashboard");
        jButton2.setBackground(new java.awt.Color(255, 164, 36));
        jButton2.setFont(new java.awt.Font("Segoe UI Variable", 1, 24)); // NOI18N
        jButton2.setForeground(new java.awt.Color(255, 255, 255));
        jButton2.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton2ActionPerformed(evt);
            }
        });
        jPanel2.add(jButton2);

        jButton1.setText("Invoice");
        jButton1.setBackground(new java.awt.Color(255, 164, 36));
        jButton1.setFont(new java.awt.Font("Segoe UI Variable", 1, 24)); // NOI18N
        jButton1.setForeground(new java.awt.Color(255, 255, 255));
        jButton1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton1ActionPerformed(evt);
            }
        });
        jPanel2.add(jButton1);

        jButton4.setText("Daily Sales");
        jButton4.setBackground(new java.awt.Color(255, 164, 36));
        jButton4.setFont(new java.awt.Font("Segoe UI Variable", 1, 24)); // NOI18N
        jButton4.setForeground(new java.awt.Color(255, 255, 255));
        jButton4.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton4ActionPerformed(evt);
            }
        });
        jPanel2.add(jButton4);

        jButton6.setText("All Sales");
        jButton6.setBackground(new java.awt.Color(255, 164, 36));
        jButton6.setFont(new java.awt.Font("Segoe UI Variable", 1, 24)); // NOI18N
        jButton6.setForeground(new java.awt.Color(255, 255, 255));
        jButton6.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton6ActionPerformed(evt);
            }
        });
        jPanel2.add(jButton6);

        jPanel1.add(jPanel2, java.awt.BorderLayout.LINE_START);

        jPanel3.setBackground(new java.awt.Color(0, 0, 0));
        jPanel3.setPreferredSize(new java.awt.Dimension(1144, 120));

        jLabel1.setText("Dashboard");
        jLabel1.setFont(new java.awt.Font("Segoe UI Variable", 1, 36)); // NOI18N
        jLabel1.setForeground(new java.awt.Color(255, 255, 255));

        jLabel2.setText("Welcome back, Cashier! Ready to serve customers today. ");
        jLabel2.setFont(new java.awt.Font("Segoe UI", 0, 14)); // NOI18N
        jLabel2.setForeground(new java.awt.Color(204, 204, 204));

        jLabel3.setIcon(new javax.swing.ImageIcon(getClass().getResource("/src/UI/Resouss/close.png"))); // NOI18N
        jLabel3.addAncestorListener(new javax.swing.event.AncestorListener() {
            public void ancestorAdded(javax.swing.event.AncestorEvent evt) {
                jLabel3AncestorAdded(evt);
            }
            public void ancestorMoved(javax.swing.event.AncestorEvent evt) {
            }
            public void ancestorRemoved(javax.swing.event.AncestorEvent evt) {
            }
        });
        jLabel3.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mouseClicked(java.awt.event.MouseEvent evt) {
                jLabel3MouseClicked(evt);
            }
        });

        jLabel51.setIcon(new javax.swing.ImageIcon(getClass().getResource("/src/UI/Resouss/logo.jpg"))); // NOI18N

        jLabel52.setText("(Cashier)");
        jLabel52.setFont(new java.awt.Font("Segoe UI Variable", 1, 14)); // NOI18N
        jLabel52.setForeground(new java.awt.Color(255, 255, 255));

        javax.swing.GroupLayout jPanel3Layout = new javax.swing.GroupLayout(jPanel3);
        jPanel3.setLayout(jPanel3Layout);
        jPanel3Layout.setHorizontalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addGap(91, 91, 91)
                        .addComponent(jLabel51))
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addGap(112, 112, 112)
                        .addComponent(jLabel52)))
                .addGap(129, 129, 129)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addComponent(jLabel2)
                        .addContainerGap(1040, Short.MAX_VALUE))
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addComponent(jLabel1, javax.swing.GroupLayout.PREFERRED_SIZE, 358, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jLabel3)
                        .addGap(29, 29, 29))))
        );
        jPanel3Layout.setVerticalGroup(
            jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel3Layout.createSequentialGroup()
                .addGap(25, 25, 25)
                .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addComponent(jLabel51)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jLabel52))
                    .addGroup(jPanel3Layout.createSequentialGroup()
                        .addGroup(jPanel3Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jLabel1, javax.swing.GroupLayout.PREFERRED_SIZE, 40, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(jLabel3))
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jLabel2)))
                .addContainerGap(10, Short.MAX_VALUE))
        );

        jPanel1.add(jPanel3, java.awt.BorderLayout.PAGE_START);

        jPanel4.setBackground(new java.awt.Color(168, 115, 0));
        jPanel4.setLayout(new java.awt.BorderLayout());

        jTabbedPane1.setBackground(new java.awt.Color(168, 115, 0));

        jPanel5.setBackground(new java.awt.Color(204, 0, 0));
        jPanel5.setLayout(new java.awt.BorderLayout());

        jPanel11.setBackground(new java.awt.Color(168, 115, 0));
        jPanel11.setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 15, 1, 15));
        jPanel11.setPreferredSize(new java.awt.Dimension(987, 200));
        jPanel11.setLayout(new javax.swing.BoxLayout(jPanel11, javax.swing.BoxLayout.LINE_AXIS));

        jPanel15.setBackground(new java.awt.Color(168, 115, 0));
        jPanel15.setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 10, 1, 10));
        jPanel15.setPreferredSize(new java.awt.Dimension(200, 160));
        jPanel15.setLayout(new java.awt.BorderLayout());

        jPanel23.setBackground(new java.awt.Color(0, 0, 0));

        jLabel4.setText("Today's Sales");
        jLabel4.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel4.setForeground(new java.awt.Color(255, 255, 255));

        jLabel5.setText("Rs. 35,560.00");
        jLabel5.setFont(new java.awt.Font("Segoe UI Variable", 0, 24)); // NOI18N
        jLabel5.setForeground(new java.awt.Color(255, 255, 255));

        jLabel6.setText("Today");
        jLabel6.setFont(new java.awt.Font("Segoe UI Variable", 1, 14)); // NOI18N
        jLabel6.setForeground(new java.awt.Color(255, 153, 0));

        jLabel7.setIcon(new javax.swing.ImageIcon(getClass().getResource("/src/UI/Resouss/money.png"))); // NOI18N

        javax.swing.GroupLayout jPanel23Layout = new javax.swing.GroupLayout(jPanel23);
        jPanel23.setLayout(jPanel23Layout);
        jPanel23Layout.setHorizontalGroup(
            jPanel23Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel23Layout.createSequentialGroup()
                .addGap(25, 25, 25)
                .addGroup(jPanel23Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel6, javax.swing.GroupLayout.PREFERRED_SIZE, 62, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jLabel5)
                    .addComponent(jLabel4))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jLabel7, javax.swing.GroupLayout.PREFERRED_SIZE, 92, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(14, 14, 14))
        );
        jPanel23Layout.setVerticalGroup(
            jPanel23Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel23Layout.createSequentialGroup()
                .addGap(24, 24, 24)
                .addComponent(jLabel4)
                .addGap(18, 18, 18)
                .addComponent(jLabel5)
                .addGap(27, 27, 27)
                .addComponent(jLabel6)
                .addContainerGap(45, Short.MAX_VALUE))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel23Layout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jLabel7, javax.swing.GroupLayout.PREFERRED_SIZE, 93, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(48, 48, 48))
        );

        jPanel15.add(jPanel23, java.awt.BorderLayout.CENTER);

        jPanel11.add(jPanel15);

        jPanel18.setBackground(new java.awt.Color(168, 115, 0));
        jPanel18.setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 10, 1, 10));
        jPanel18.setPreferredSize(new java.awt.Dimension(200, 198));
        jPanel18.setLayout(new java.awt.BorderLayout());

        jPanel20.setBackground(new java.awt.Color(0, 0, 0));

        jLabel16.setText("Monthly Sales");
        jLabel16.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel16.setForeground(new java.awt.Color(255, 255, 255));

        jLabel17.setText("Rs. 35,560.00");
        jLabel17.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel17.setForeground(new java.awt.Color(255, 255, 255));

        jLabel18.setText("This month");
        jLabel18.setFont(new java.awt.Font("Segoe UI Variable", 1, 14)); // NOI18N
        jLabel18.setForeground(new java.awt.Color(255, 153, 0));

        jLabel19.setIcon(new javax.swing.ImageIcon(getClass().getResource("/src/UI/Resouss/money.png"))); // NOI18N

        javax.swing.GroupLayout jPanel20Layout = new javax.swing.GroupLayout(jPanel20);
        jPanel20.setLayout(jPanel20Layout);
        jPanel20Layout.setHorizontalGroup(
            jPanel20Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel20Layout.createSequentialGroup()
                .addGap(25, 25, 25)
                .addGroup(jPanel20Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel17)
                    .addComponent(jLabel16)
                    .addComponent(jLabel18, javax.swing.GroupLayout.PREFERRED_SIZE, 78, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jLabel19, javax.swing.GroupLayout.PREFERRED_SIZE, 92, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(14, 14, 14))
        );
        jPanel20Layout.setVerticalGroup(
            jPanel20Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel20Layout.createSequentialGroup()
                .addGap(24, 24, 24)
                .addComponent(jLabel16)
                .addGap(18, 18, 18)
                .addComponent(jLabel17)
                .addGap(27, 27, 27)
                .addComponent(jLabel18)
                .addContainerGap(47, Short.MAX_VALUE))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel20Layout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jLabel19, javax.swing.GroupLayout.PREFERRED_SIZE, 93, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(48, 48, 48))
        );

        jPanel18.add(jPanel20, java.awt.BorderLayout.CENTER);

        jPanel11.add(jPanel18);

        jPanel16.setBackground(new java.awt.Color(168, 115, 0));
        jPanel16.setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 10, 1, 10));
        jPanel16.setPreferredSize(new java.awt.Dimension(200, 198));
        jPanel16.setLayout(new java.awt.BorderLayout());

        jPanel22.setBackground(new java.awt.Color(0, 0, 0));

        jLabel8.setText("Food Sales");
        jLabel8.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel8.setForeground(new java.awt.Color(255, 255, 255));

        jLabel9.setText("Count : 28");
        jLabel9.setFont(new java.awt.Font("Segoe UI Variable", 0, 24)); // NOI18N
        jLabel9.setForeground(new java.awt.Color(255, 255, 255));

        jLabel10.setText("Today");
        jLabel10.setFont(new java.awt.Font("Segoe UI Variable", 1, 14)); // NOI18N
        jLabel10.setForeground(new java.awt.Color(255, 153, 0));

        jLabel11.setIcon(new javax.swing.ImageIcon(getClass().getResource("/src/UI/Resouss/burger.png"))); // NOI18N

        javax.swing.GroupLayout jPanel22Layout = new javax.swing.GroupLayout(jPanel22);
        jPanel22.setLayout(jPanel22Layout);
        jPanel22Layout.setHorizontalGroup(
            jPanel22Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel22Layout.createSequentialGroup()
                .addGap(25, 25, 25)
                .addGroup(jPanel22Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel10, javax.swing.GroupLayout.PREFERRED_SIZE, 62, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jLabel9)
                    .addComponent(jLabel8))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 84, Short.MAX_VALUE)
                .addComponent(jLabel11, javax.swing.GroupLayout.PREFERRED_SIZE, 92, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(14, 14, 14))
        );
        jPanel22Layout.setVerticalGroup(
            jPanel22Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel22Layout.createSequentialGroup()
                .addGap(24, 24, 24)
                .addComponent(jLabel8)
                .addGap(18, 18, 18)
                .addComponent(jLabel9)
                .addGap(27, 27, 27)
                .addComponent(jLabel10)
                .addContainerGap(45, Short.MAX_VALUE))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel22Layout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jLabel11, javax.swing.GroupLayout.PREFERRED_SIZE, 93, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(48, 48, 48))
        );

        jPanel16.add(jPanel22, java.awt.BorderLayout.CENTER);

        jPanel11.add(jPanel16);

        jPanel17.setBackground(new java.awt.Color(168, 115, 0));
        jPanel17.setBorder(javax.swing.BorderFactory.createEmptyBorder(1, 10, 1, 10));
        jPanel17.setPreferredSize(new java.awt.Dimension(200, 198));
        jPanel17.setLayout(new java.awt.BorderLayout());

        jPanel21.setBackground(new java.awt.Color(0, 0, 0));

        jLabel12.setText("Room Booking");
        jLabel12.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel12.setForeground(new java.awt.Color(255, 255, 255));

        jLabel13.setText("Count : 12");
        jLabel13.setFont(new java.awt.Font("Segoe UI Variable", 0, 24)); // NOI18N
        jLabel13.setForeground(new java.awt.Color(255, 255, 255));

        jLabel14.setText("Today");
        jLabel14.setFont(new java.awt.Font("Segoe UI Variable", 1, 14)); // NOI18N
        jLabel14.setForeground(new java.awt.Color(255, 153, 0));

        jLabel15.setIcon(new javax.swing.ImageIcon(getClass().getResource("/src/UI/Resouss/double-bed.png"))); // NOI18N

        javax.swing.GroupLayout jPanel21Layout = new javax.swing.GroupLayout(jPanel21);
        jPanel21.setLayout(jPanel21Layout);
        jPanel21Layout.setHorizontalGroup(
            jPanel21Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel21Layout.createSequentialGroup()
                .addGap(25, 25, 25)
                .addGroup(jPanel21Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel14, javax.swing.GroupLayout.PREFERRED_SIZE, 62, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jLabel13)
                    .addComponent(jLabel12, javax.swing.GroupLayout.DEFAULT_SIZE, 182, Short.MAX_VALUE))
                .addGap(12, 12, 12)
                .addComponent(jLabel15, javax.swing.GroupLayout.PREFERRED_SIZE, 92, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(14, 14, 14))
        );
        jPanel21Layout.setVerticalGroup(
            jPanel21Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel21Layout.createSequentialGroup()
                .addGap(24, 24, 24)
                .addComponent(jLabel12)
                .addGap(18, 18, 18)
                .addComponent(jLabel13)
                .addGap(27, 27, 27)
                .addComponent(jLabel14)
                .addContainerGap(45, Short.MAX_VALUE))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel21Layout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jLabel15, javax.swing.GroupLayout.PREFERRED_SIZE, 93, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(48, 48, 48))
        );

        jPanel17.add(jPanel21, java.awt.BorderLayout.CENTER);

        jPanel11.add(jPanel17);

        jPanel5.add(jPanel11, java.awt.BorderLayout.PAGE_START);

        jPanel12.setBackground(new java.awt.Color(168, 115, 0));
        jPanel12.setBorder(javax.swing.BorderFactory.createEmptyBorder(25, 25, 25, 25));
        jPanel12.setLayout(new java.awt.BorderLayout(25, 25));

        jPanel13.setBackground(new java.awt.Color(0, 0, 0));
        jPanel13.setPreferredSize(new java.awt.Dimension(500, 538));

        jLabel20.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel20.setText("Food Orders");
        jLabel20.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel20.setForeground(new java.awt.Color(255, 255, 255));

        jLabel21.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel21.setText("Take Customer food orders and generate invoices");
        jLabel21.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel21.setForeground(new java.awt.Color(204, 204, 204));

        jButton9.setText("Start New Order");
        jButton9.setBackground(new java.awt.Color(255, 153, 0));
        jButton9.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jButton9.setForeground(new java.awt.Color(255, 255, 255));
        jButton9.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton9ActionPerformed(evt);
            }
        });

        jLabel55.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel55.setIcon(new javax.swing.ImageIcon(getClass().getResource("/src/UI/Resouss/addfood.png"))); // NOI18N

        javax.swing.GroupLayout jPanel13Layout = new javax.swing.GroupLayout(jPanel13);
        jPanel13.setLayout(jPanel13Layout);
        jPanel13Layout.setHorizontalGroup(
            jPanel13Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel13Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel13Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel21, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(jLabel20, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGroup(jPanel13Layout.createSequentialGroup()
                        .addGap(0, 111, Short.MAX_VALUE)
                        .addComponent(jButton9, javax.swing.GroupLayout.PREFERRED_SIZE, 452, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(0, 111, Short.MAX_VALUE))
                    .addComponent(jLabel55, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addContainerGap())
        );
        jPanel13Layout.setVerticalGroup(
            jPanel13Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel13Layout.createSequentialGroup()
                .addGap(100, 100, 100)
                .addComponent(jLabel55)
                .addGap(38, 38, 38)
                .addComponent(jLabel20)
                .addGap(18, 18, 18)
                .addComponent(jLabel21)
                .addGap(45, 45, 45)
                .addComponent(jButton9, javax.swing.GroupLayout.PREFERRED_SIZE, 66, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(65, 65, 65))
        );

        jPanel12.add(jPanel13, java.awt.BorderLayout.CENTER);

        jPanel14.setBackground(new java.awt.Color(0, 0, 0));
        jPanel14.setPreferredSize(new java.awt.Dimension(650, 538));

        jLabel53.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel53.setText("Room Rental");
        jLabel53.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel53.setForeground(new java.awt.Color(255, 255, 255));

        jLabel54.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel54.setText("Book Rooms and manage Rental Payments");
        jLabel54.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel54.setForeground(new java.awt.Color(204, 204, 204));

        jButton17.setText("Book Room");
        jButton17.setBackground(new java.awt.Color(255, 153, 0));
        jButton17.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jButton17.setForeground(new java.awt.Color(255, 255, 255));
        jButton17.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton17ActionPerformed(evt);
            }
        });

        jLabel56.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel56.setIcon(new javax.swing.ImageIcon(getClass().getResource("/src/UI/Resouss/rombook.png"))); // NOI18N

        javax.swing.GroupLayout jPanel14Layout = new javax.swing.GroupLayout(jPanel14);
        jPanel14.setLayout(jPanel14Layout);
        jPanel14Layout.setHorizontalGroup(
            jPanel14Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jLabel53, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addComponent(jLabel54, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
            .addGroup(jPanel14Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel14Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jLabel56, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel14Layout.createSequentialGroup()
                        .addGap(0, 100, Short.MAX_VALUE)
                        .addComponent(jButton17, javax.swing.GroupLayout.PREFERRED_SIZE, 452, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(0, 86, Short.MAX_VALUE)))
                .addContainerGap())
        );
        jPanel14Layout.setVerticalGroup(
            jPanel14Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel14Layout.createSequentialGroup()
                .addGap(100, 100, 100)
                .addComponent(jLabel56)
                .addGap(38, 38, 38)
                .addComponent(jLabel53)
                .addGap(18, 18, 18)
                .addComponent(jLabel54)
                .addGap(45, 45, 45)
                .addComponent(jButton17, javax.swing.GroupLayout.PREFERRED_SIZE, 66, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(63, 63, 63))
        );

        jPanel12.add(jPanel14, java.awt.BorderLayout.LINE_END);

        jPanel5.add(jPanel12, java.awt.BorderLayout.CENTER);

        jTabbedPane1.addTab("", jPanel5);

        jPanel7.setBackground(new java.awt.Color(168, 115, 0));
        jPanel7.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 20, 20, 20));
        jPanel7.setLayout(new java.awt.BorderLayout(0, 20));

        jPanel25.setBackground(new java.awt.Color(0, 0, 0));

        jLabel26.setText("All Invoice View");
        jLabel26.setFont(new java.awt.Font("Segoe UI Variable", 1, 24)); // NOI18N
        jLabel26.setForeground(new java.awt.Color(255, 255, 255));

        jButton10.setText("Search");
        jButton10.setBackground(new java.awt.Color(0, 51, 255));
        jButton10.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jButton10.setForeground(new java.awt.Color(255, 255, 255));
        jButton10.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton10ActionPerformed(evt);
            }
        });

        jComboBox4.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jComboBox4.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Item 1", "Item 2", "Item 3", "Item 4" }));
        jComboBox4.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                jComboBox4ItemStateChanged(evt);
            }
        });

        jLabel49.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel49.setForeground(new java.awt.Color(255, 255, 255));
        jLabel49.setText("Date Range :");

        javax.swing.GroupLayout jPanel25Layout = new javax.swing.GroupLayout(jPanel25);
        jPanel25.setLayout(jPanel25Layout);
        jPanel25Layout.setHorizontalGroup(
            jPanel25Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel25Layout.createSequentialGroup()
                .addGap(50, 50, 50)
                .addComponent(jLabel26, javax.swing.GroupLayout.PREFERRED_SIZE, 223, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 226, Short.MAX_VALUE)
                .addComponent(jLabel49, javax.swing.GroupLayout.PREFERRED_SIZE, 111, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jComboBox4, javax.swing.GroupLayout.PREFERRED_SIZE, 252, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(39, 39, 39)
                .addComponent(jTextField3, javax.swing.GroupLayout.PREFERRED_SIZE, 274, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jButton10, javax.swing.GroupLayout.PREFERRED_SIZE, 109, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(63, 63, 63))
        );
        jPanel25Layout.setVerticalGroup(
            jPanel25Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel25Layout.createSequentialGroup()
                .addGroup(jPanel25Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel25Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                        .addGroup(jPanel25Layout.createSequentialGroup()
                            .addGap(31, 31, 31)
                            .addComponent(jButton10, javax.swing.GroupLayout.PREFERRED_SIZE, 39, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGroup(javax.swing.GroupLayout.Alignment.LEADING, jPanel25Layout.createSequentialGroup()
                            .addGap(31, 31, 31)
                            .addGroup(jPanel25Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                                .addComponent(jLabel26, javax.swing.GroupLayout.PREFERRED_SIZE, 31, javax.swing.GroupLayout.PREFERRED_SIZE)
                                .addComponent(jTextField3, javax.swing.GroupLayout.PREFERRED_SIZE, 39, javax.swing.GroupLayout.PREFERRED_SIZE))))
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel25Layout.createSequentialGroup()
                        .addContainerGap()
                        .addGroup(jPanel25Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                            .addComponent(jComboBox4, javax.swing.GroupLayout.DEFAULT_SIZE, 39, Short.MAX_VALUE)
                            .addComponent(jLabel49, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))))
                .addContainerGap(30, Short.MAX_VALUE))
        );

        jPanel7.add(jPanel25, java.awt.BorderLayout.PAGE_START);

        jPanel26.setBackground(new java.awt.Color(0, 0, 0));
        jPanel26.setBorder(javax.swing.BorderFactory.createEmptyBorder(15, 25, 25, 25));
        jPanel26.setLayout(new java.awt.BorderLayout());

        jPanel29.setBackground(new java.awt.Color(0, 0, 0));

        jTable2.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null}
            },
            new String [] {
                "Title 1", "Title 2", "Title 3", "Title 4"
            }
        ));
        jScrollPane2.setViewportView(jTable2);

        jLabel50.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel50.setForeground(new java.awt.Color(255, 255, 255));
        jLabel50.setText(" Invoices : ");

        jLabel78.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel78.setForeground(new java.awt.Color(255, 255, 255));
        jLabel78.setText("0");

        jLabel81.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel81.setForeground(new java.awt.Color(255, 255, 255));
        jLabel81.setText("Total : ");

        jLabel82.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel82.setForeground(new java.awt.Color(255, 255, 255));
        jLabel82.setText("Rs 18,500.00");

        javax.swing.GroupLayout jPanel29Layout = new javax.swing.GroupLayout(jPanel29);
        jPanel29.setLayout(jPanel29Layout);
        jPanel29Layout.setHorizontalGroup(
            jPanel29Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel29Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel29Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel29Layout.createSequentialGroup()
                        .addComponent(jScrollPane2, javax.swing.GroupLayout.DEFAULT_SIZE, 1309, Short.MAX_VALUE)
                        .addContainerGap())
                    .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel29Layout.createSequentialGroup()
                        .addComponent(jLabel50)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jLabel78, javax.swing.GroupLayout.PREFERRED_SIZE, 170, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addComponent(jLabel81)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jLabel82, javax.swing.GroupLayout.PREFERRED_SIZE, 286, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(16, 16, 16))))
        );
        jPanel29Layout.setVerticalGroup(
            jPanel29Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel29Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jScrollPane2, javax.swing.GroupLayout.DEFAULT_SIZE, 705, Short.MAX_VALUE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel29Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel29Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jLabel82, javax.swing.GroupLayout.PREFERRED_SIZE, 24, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel81))
                    .addGroup(jPanel29Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jLabel78, javax.swing.GroupLayout.PREFERRED_SIZE, 24, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel50)))
                .addContainerGap())
        );

        jPanel26.add(jPanel29, java.awt.BorderLayout.CENTER);

        jPanel7.add(jPanel26, java.awt.BorderLayout.CENTER);

        jTabbedPane1.addTab("", jPanel7);

        jPanel9.setBackground(new java.awt.Color(168, 115, 0));
        jPanel9.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 20, 20, 20));
        jPanel9.setLayout(new java.awt.BorderLayout());

        jPanel35.setBackground(new java.awt.Color(0, 0, 0));
        jPanel35.setLayout(new java.awt.BorderLayout());

        jPanel50.setBackground(new java.awt.Color(0, 0, 0));

        jLabel65.setText("Daily Sales View");
        jLabel65.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel65.setForeground(new java.awt.Color(255, 255, 255));

        jButton12.setText("Search");
        jButton12.setBackground(new java.awt.Color(0, 0, 255));
        jButton12.setFont(new java.awt.Font("Segoe UI Variable", 1, 16)); // NOI18N
        jButton12.setForeground(new java.awt.Color(255, 255, 255));
        jButton12.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton12ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel50Layout = new javax.swing.GroupLayout(jPanel50);
        jPanel50.setLayout(jPanel50Layout);
        jPanel50Layout.setHorizontalGroup(
            jPanel50Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel50Layout.createSequentialGroup()
                .addGap(30, 30, 30)
                .addComponent(jLabel65)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 666, Short.MAX_VALUE)
                .addComponent(jTextField2, javax.swing.GroupLayout.PREFERRED_SIZE, 285, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(26, 26, 26)
                .addComponent(jButton12, javax.swing.GroupLayout.PREFERRED_SIZE, 149, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(60, 60, 60))
        );
        jPanel50Layout.setVerticalGroup(
            jPanel50Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel50Layout.createSequentialGroup()
                .addGap(36, 36, 36)
                .addGroup(jPanel50Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING)
                    .addComponent(jButton12, javax.swing.GroupLayout.PREFERRED_SIZE, 46, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(jPanel50Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jLabel65)
                        .addComponent(jTextField2, javax.swing.GroupLayout.PREFERRED_SIZE, 44, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap(39, Short.MAX_VALUE))
        );

        jPanel35.add(jPanel50, java.awt.BorderLayout.PAGE_START);

        jPanel36.setBackground(new java.awt.Color(0, 0, 0));
        jPanel36.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 20, 10));
        jPanel36.setLayout(new java.awt.BorderLayout());

        jTable1.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null},
                {null, null, null, null}
            },
            new String [] {
                "Title 1", "Title 2", "Title 3", "Title 4"
            }
        ));
        jScrollPane1.setViewportView(jTable1);

        jPanel36.add(jScrollPane1, java.awt.BorderLayout.CENTER);

        jPanel35.add(jPanel36, java.awt.BorderLayout.CENTER);

        jPanel9.add(jPanel35, java.awt.BorderLayout.CENTER);

        jPanel37.setPreferredSize(new java.awt.Dimension(1359, 50));

        jLabel43.setText("Total : ");
        jLabel43.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel43.setForeground(new java.awt.Color(255, 255, 255));

        jLabel44.setText("Rs 18,500.00");
        jLabel44.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel44.setForeground(new java.awt.Color(255, 255, 255));

        jLabel47.setText("Total Invoices: ");
        jLabel47.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel47.setForeground(new java.awt.Color(255, 255, 255));

        jLabel48.setText("0");
        jLabel48.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel48.setForeground(new java.awt.Color(255, 255, 255));

        javax.swing.GroupLayout jPanel37Layout = new javax.swing.GroupLayout(jPanel37);
        jPanel37.setLayout(jPanel37Layout);
        jPanel37Layout.setHorizontalGroup(
            jPanel37Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel37Layout.createSequentialGroup()
                .addContainerGap(660, Short.MAX_VALUE)
                .addComponent(jLabel47)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jLabel48, javax.swing.GroupLayout.PREFERRED_SIZE, 170, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jLabel43)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jLabel44, javax.swing.GroupLayout.PREFERRED_SIZE, 286, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(23, 23, 23))
        );
        jPanel37Layout.setVerticalGroup(
            jPanel37Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel37Layout.createSequentialGroup()
                .addGroup(jPanel37Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel37Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jLabel44, javax.swing.GroupLayout.PREFERRED_SIZE, 24, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel43))
                    .addGroup(jPanel37Layout.createSequentialGroup()
                        .addContainerGap()
                        .addGroup(jPanel37Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                            .addComponent(jLabel48, javax.swing.GroupLayout.PREFERRED_SIZE, 24, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(jLabel47))))
                .addContainerGap(14, Short.MAX_VALUE))
        );

        jPanel9.add(jPanel37, java.awt.BorderLayout.PAGE_END);

        jTabbedPane1.addTab("", jPanel9);

        jPanel6.setBackground(new java.awt.Color(168, 115, 0));
        jPanel6.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 20, 20, 20));
        jPanel6.setLayout(new java.awt.BorderLayout(20, 20));

        jPanel10.setBackground(new java.awt.Color(168, 115, 0));
        jPanel10.setPreferredSize(new java.awt.Dimension(800, 758));
        jPanel10.setLayout(new java.awt.BorderLayout(10, 15));

        jPanel44.setBackground(new java.awt.Color(102, 51, 255));
        jPanel44.setLayout(new java.awt.BorderLayout());

        jPanel46.setBackground(new java.awt.Color(0, 0, 0));
        jPanel46.setPreferredSize(new java.awt.Dimension(839, 40));
        jPanel46.setRequestFocusEnabled(false);

        jLabel64.setText("Menu Items");
        jLabel64.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel64.setForeground(new java.awt.Color(255, 255, 255));

        javax.swing.GroupLayout jPanel46Layout = new javax.swing.GroupLayout(jPanel46);
        jPanel46.setLayout(jPanel46Layout);
        jPanel46Layout.setHorizontalGroup(
            jPanel46Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel46Layout.createSequentialGroup()
                .addGap(18, 18, 18)
                .addComponent(jLabel64)
                .addContainerGap(718, Short.MAX_VALUE))
        );
        jPanel46Layout.setVerticalGroup(
            jPanel46Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel46Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jLabel64)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        jPanel44.add(jPanel46, java.awt.BorderLayout.PAGE_START);

        jPanel47.setBackground(new java.awt.Color(0, 0, 0));
        jPanel47.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 10, 10));
        jPanel47.setLayout(new java.awt.BorderLayout());
        jPanel44.add(jPanel47, java.awt.BorderLayout.CENTER);

        jPanel10.add(jPanel44, java.awt.BorderLayout.CENTER);

        jPanel51.setBackground(new java.awt.Color(0, 0, 0));
        jPanel51.setBorder(javax.swing.BorderFactory.createEmptyBorder(15, 15, 15, 15));
        jPanel51.setPreferredSize(new java.awt.Dimension(800, 90));
        jPanel51.setLayout(new java.awt.BorderLayout());

        jPanel52.setBackground(new java.awt.Color(51, 51, 51));

        jTextField5.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) {
                jTextField5KeyReleased(evt);
            }
        });

        jButton16.setText("Search");
        jButton16.setBackground(new java.awt.Color(255, 153, 0));
        jButton16.setFont(new java.awt.Font("Segoe UI Variable", 1, 14)); // NOI18N
        jButton16.setForeground(new java.awt.Color(255, 255, 255));
        jButton16.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton16ActionPerformed(evt);
            }
        });

        jLabel67.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel67.setText("Categories: ");
        jLabel67.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel67.setForeground(new java.awt.Color(255, 255, 255));

        jComboBox3.setFont(new java.awt.Font("Segoe UI Variable", 0, 18)); // NOI18N
        jComboBox3.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                jComboBox3ItemStateChanged(evt);
            }
        });
        jComboBox3.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jComboBox3ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel52Layout = new javax.swing.GroupLayout(jPanel52);
        jPanel52.setLayout(jPanel52Layout);
        jPanel52Layout.setHorizontalGroup(
            jPanel52Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel52Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jLabel67, javax.swing.GroupLayout.PREFERRED_SIZE, 119, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jComboBox3, javax.swing.GroupLayout.PREFERRED_SIZE, 259, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jTextField5, javax.swing.GroupLayout.PREFERRED_SIZE, 212, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jButton16)
                .addGap(20, 20, 20))
        );
        jPanel52Layout.setVerticalGroup(
            jPanel52Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel52Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel52Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                    .addGroup(jPanel52Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jButton16, javax.swing.GroupLayout.PREFERRED_SIZE, 44, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel67)
                        .addComponent(jComboBox3, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addComponent(jTextField5))
                .addContainerGap(8, Short.MAX_VALUE))
        );

        jPanel51.add(jPanel52, java.awt.BorderLayout.CENTER);

        jPanel10.add(jPanel51, java.awt.BorderLayout.PAGE_START);

        jPanel43.setBackground(new java.awt.Color(0, 0, 0));
        jPanel43.setPreferredSize(new java.awt.Dimension(800, 250));
        jPanel43.setLayout(new java.awt.BorderLayout());

        jPanel45.setBackground(new java.awt.Color(0, 0, 0));
        jPanel45.setPreferredSize(new java.awt.Dimension(839, 150));

        jLabel66.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jLabel66.setText("Count: ");
        jLabel66.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel66.setForeground(new java.awt.Color(255, 255, 255));

        jComboBox2.setFont(new java.awt.Font("Segoe UI Variable", 0, 18)); // NOI18N
        jComboBox2.addItemListener(new java.awt.event.ItemListener() {
            public void itemStateChanged(java.awt.event.ItemEvent evt) {
                jComboBox2ItemStateChanged(evt);
            }
        });
        jComboBox2.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jComboBox2ActionPerformed(evt);
            }
        });

        jLabel69.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel69.setText("Total: ");
        jLabel69.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel69.setForeground(new java.awt.Color(255, 255, 255));

        jLabel70.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jLabel70.setText("0.00");
        jLabel70.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel70.setForeground(new java.awt.Color(255, 255, 255));

        jLabel71.setHorizontalAlignment(javax.swing.SwingConstants.LEFT);
        jLabel71.setText("Rooms: ");
        jLabel71.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel71.setForeground(new java.awt.Color(255, 255, 255));

        jSpinner1.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jSpinner1.addChangeListener(new javax.swing.event.ChangeListener() {
            public void stateChanged(javax.swing.event.ChangeEvent evt) {
                jSpinner1StateChanged(evt);
            }
        });

        jButton8.setText("Add");
        jButton8.setBackground(new java.awt.Color(0, 102, 255));
        jButton8.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jButton8.setForeground(new java.awt.Color(255, 255, 255));
        jButton8.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton8ActionPerformed(evt);
            }
        });

        jLabel73.setText("Pool Access");
        jLabel73.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel73.setForeground(new java.awt.Color(255, 255, 255));

        jLabel68.setHorizontalAlignment(javax.swing.SwingConstants.CENTER);
        jLabel68.setText("Persons: ");
        jLabel68.setFont(new java.awt.Font("Segoe UI Variable", 1, 16)); // NOI18N
        jLabel68.setForeground(new java.awt.Color(255, 255, 255));

        jSpinner2.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N

        jSpinner3.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N

        jLabel74.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel74.setText("Hours:");
        jLabel74.setFont(new java.awt.Font("Segoe UI Variable", 1, 16)); // NOI18N
        jLabel74.setForeground(new java.awt.Color(255, 255, 255));

        jButton18.setText("Add");
        jButton18.setBackground(new java.awt.Color(0, 153, 51));
        jButton18.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jButton18.setForeground(new java.awt.Color(255, 255, 255));
        jButton18.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton18ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel31Layout = new javax.swing.GroupLayout(jPanel31);
        jPanel31.setLayout(jPanel31Layout);
        jPanel31Layout.setHorizontalGroup(
            jPanel31Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel31Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jLabel73, javax.swing.GroupLayout.PREFERRED_SIZE, 134, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jLabel68, javax.swing.GroupLayout.PREFERRED_SIZE, 112, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jSpinner2, javax.swing.GroupLayout.PREFERRED_SIZE, 83, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jLabel74, javax.swing.GroupLayout.PREFERRED_SIZE, 93, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jSpinner3, javax.swing.GroupLayout.PREFERRED_SIZE, 78, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 197, Short.MAX_VALUE)
                .addComponent(jButton18)
                .addContainerGap())
        );
        jPanel31Layout.setVerticalGroup(
            jPanel31Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel31Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel31Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING, false)
                    .addComponent(jSpinner3, javax.swing.GroupLayout.Alignment.LEADING, javax.swing.GroupLayout.DEFAULT_SIZE, 32, Short.MAX_VALUE)
                    .addGroup(jPanel31Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jSpinner2, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel74, javax.swing.GroupLayout.PREFERRED_SIZE, 31, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(jPanel31Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                        .addComponent(jLabel73, javax.swing.GroupLayout.PREFERRED_SIZE, 31, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGroup(jPanel31Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(jButton18, javax.swing.GroupLayout.Alignment.TRAILING)
                            .addComponent(jLabel68, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.PREFERRED_SIZE, 31, javax.swing.GroupLayout.PREFERRED_SIZE))))
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );

        javax.swing.GroupLayout jPanel45Layout = new javax.swing.GroupLayout(jPanel45);
        jPanel45.setLayout(jPanel45Layout);
        jPanel45Layout.setHorizontalGroup(
            jPanel45Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel45Layout.createSequentialGroup()
                .addGap(18, 18, 18)
                .addGroup(jPanel45Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel45Layout.createSequentialGroup()
                        .addComponent(jLabel71)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jComboBox2, 0, 299, Short.MAX_VALUE)
                        .addGap(18, 18, 18)
                        .addComponent(jLabel66, javax.swing.GroupLayout.PREFERRED_SIZE, 67, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addComponent(jSpinner1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jLabel69, javax.swing.GroupLayout.PREFERRED_SIZE, 56, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jLabel70, javax.swing.GroupLayout.PREFERRED_SIZE, 133, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jButton8, javax.swing.GroupLayout.PREFERRED_SIZE, 75, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addComponent(jPanel31, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(18, 18, 18))
        );
        jPanel45Layout.setVerticalGroup(
            jPanel45Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel45Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel45Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.TRAILING, false)
                    .addGroup(javax.swing.GroupLayout.Alignment.LEADING, jPanel45Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jLabel70, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(jButton8, javax.swing.GroupLayout.PREFERRED_SIZE, 46, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel69)
                        .addComponent(jSpinner1, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel66))
                    .addGroup(jPanel45Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jComboBox2, javax.swing.GroupLayout.PREFERRED_SIZE, 45, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel71)))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, 37, Short.MAX_VALUE)
                .addComponent(jPanel31, javax.swing.GroupLayout.PREFERRED_SIZE, 43, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18))
        );

        jPanel43.add(jPanel45, java.awt.BorderLayout.PAGE_END);

        jPanel30.setBackground(new java.awt.Color(0, 0, 0));
        jPanel30.setPreferredSize(new java.awt.Dimension(1359, 100));

        jLabel72.setText("Select Rooms & Services");
        jLabel72.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jLabel72.setForeground(new java.awt.Color(255, 255, 255));

        jLabel45.setText("Check in Date:");
        jLabel45.setFont(new java.awt.Font("Segoe UI Variable", 1, 16)); // NOI18N
        jLabel45.setForeground(new java.awt.Color(255, 255, 255));

        jLabel46.setText("Check out Date:");
        jLabel46.setFont(new java.awt.Font("Segoe UI Variable", 1, 16)); // NOI18N
        jLabel46.setForeground(new java.awt.Color(255, 255, 255));

        jButton20.setText("Set");
        jButton20.setBackground(new java.awt.Color(102, 102, 102));
        jButton20.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jButton20.setForeground(new java.awt.Color(255, 255, 255));
        jButton20.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton20ActionPerformed(evt);
            }
        });

        jButton22.setText("Change");
        jButton22.setBackground(new java.awt.Color(153, 0, 51));
        jButton22.setFont(new java.awt.Font("Segoe UI Variable", 1, 16)); // NOI18N
        jButton22.setForeground(new java.awt.Color(255, 255, 255));
        jButton22.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton22ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel30Layout = new javax.swing.GroupLayout(jPanel30);
        jPanel30.setLayout(jPanel30Layout);
        jPanel30Layout.setHorizontalGroup(
            jPanel30Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel30Layout.createSequentialGroup()
                .addGap(18, 18, 18)
                .addComponent(jLabel45, javax.swing.GroupLayout.PREFERRED_SIZE, 107, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(datePicker3, javax.swing.GroupLayout.PREFERRED_SIZE, 198, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(24, 24, 24)
                .addComponent(jLabel46, javax.swing.GroupLayout.PREFERRED_SIZE, 122, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(datePicker4, javax.swing.GroupLayout.PREFERRED_SIZE, 176, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jButton22, javax.swing.GroupLayout.PREFERRED_SIZE, 91, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jButton20)
                .addGap(18, 18, 18))
            .addGroup(jPanel30Layout.createSequentialGroup()
                .addGap(17, 17, 17)
                .addComponent(jLabel72, javax.swing.GroupLayout.PREFERRED_SIZE, 268, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        jPanel30Layout.setVerticalGroup(
            jPanel30Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel30Layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jLabel72)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel30Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel30Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                        .addComponent(jLabel45)
                        .addComponent(datePicker3, javax.swing.GroupLayout.PREFERRED_SIZE, 36, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jLabel46)
                        .addComponent(datePicker4, javax.swing.GroupLayout.PREFERRED_SIZE, 36, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addComponent(jButton20, javax.swing.GroupLayout.PREFERRED_SIZE, 36, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(jButton22, javax.swing.GroupLayout.Alignment.TRAILING, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addGap(16, 16, 16))
        );

        jPanel43.add(jPanel30, java.awt.BorderLayout.PAGE_START);

        jPanel10.add(jPanel43, java.awt.BorderLayout.PAGE_END);

        jPanel6.add(jPanel10, java.awt.BorderLayout.CENTER);

        jPanel40.setBackground(new java.awt.Color(0, 255, 0));
        jPanel40.setPreferredSize(new java.awt.Dimension(500, 758));
        jPanel40.setLayout(new java.awt.BorderLayout());

        jPanel19.setBackground(new java.awt.Color(0, 0, 0));
        jPanel19.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5));
        jPanel19.setPreferredSize(new java.awt.Dimension(850, 450));
        jPanel19.setRequestFocusEnabled(false);
        jPanel19.setLayout(new java.awt.BorderLayout());

        jPanel41.setBackground(new java.awt.Color(0, 0, 0));
        jPanel41.setPreferredSize(new java.awt.Dimension(490, 70));

        jLabel63.setText("Current Order");
        jLabel63.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel63.setForeground(new java.awt.Color(255, 255, 255));

        jButton19.setText("Add new Customer");
        jButton19.setBackground(new java.awt.Color(0, 153, 51));
        jButton19.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jButton19.setForeground(new java.awt.Color(255, 255, 255));
        jButton19.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton19ActionPerformed(evt);
            }
        });

        jButton21.setText("Continue Advance Payment");
        jButton21.setBackground(new java.awt.Color(0, 102, 255));
        jButton21.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jButton21.setForeground(new java.awt.Color(255, 255, 255));
        jButton21.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton21ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel41Layout = new javax.swing.GroupLayout(jPanel41);
        jPanel41.setLayout(jPanel41Layout);
        jPanel41Layout.setHorizontalGroup(
            jPanel41Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel41Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel41Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(jPanel41Layout.createSequentialGroup()
                        .addComponent(jLabel63, javax.swing.GroupLayout.PREFERRED_SIZE, 118, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(0, 0, Short.MAX_VALUE))
                    .addGroup(jPanel41Layout.createSequentialGroup()
                        .addComponent(jButton19, javax.swing.GroupLayout.DEFAULT_SIZE, 204, Short.MAX_VALUE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jButton21, javax.swing.GroupLayout.PREFERRED_SIZE, 268, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap())
        );
        jPanel41Layout.setVerticalGroup(
            jPanel41Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel41Layout.createSequentialGroup()
                .addComponent(jLabel63, javax.swing.GroupLayout.PREFERRED_SIZE, 17, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel41Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jButton19)
                    .addComponent(jButton21))
                .addGap(0, 0, Short.MAX_VALUE))
        );

        jPanel19.add(jPanel41, java.awt.BorderLayout.PAGE_START);

        jPanel42.setPreferredSize(new java.awt.Dimension(450, 350));

        jLabel75.setText("NIC :");
        jLabel75.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel75.setForeground(new java.awt.Color(255, 255, 255));

        jTable3.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null},
                {null, null, null},
                {null, null, null},
                {null, null, null}
            },
            new String [] {
                "Item", "Qty", "Total"
            }
        ) {
            boolean[] canEdit = new boolean [] {
                false, false, false
            };

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        jScrollPane3.setViewportView(jTable3);
        if (jTable3.getColumnModel().getColumnCount() > 0) {
            jTable3.getColumnModel().getColumn(0).setResizable(false);
            jTable3.getColumnModel().getColumn(0).setPreferredWidth(50);
            jTable3.getColumnModel().getColumn(1).setResizable(false);
            jTable3.getColumnModel().getColumn(1).setPreferredWidth(10);
            jTable3.getColumnModel().getColumn(2).setResizable(false);
            jTable3.getColumnModel().getColumn(2).setPreferredWidth(2);
        }

        jLabel77.setText("Invoice no:");
        jLabel77.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel77.setForeground(new java.awt.Color(255, 255, 255));

        jLabel79.setText("...");
        jLabel79.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel79.setForeground(new java.awt.Color(255, 255, 255));

        jLabel80.setText("...");
        jLabel80.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel80.setForeground(new java.awt.Color(255, 255, 255));

        javax.swing.GroupLayout jPanel42Layout = new javax.swing.GroupLayout(jPanel42);
        jPanel42.setLayout(jPanel42Layout);
        jPanel42Layout.setHorizontalGroup(
            jPanel42Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel42Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel42Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jScrollPane3, javax.swing.GroupLayout.DEFAULT_SIZE, 478, Short.MAX_VALUE)
                    .addGroup(jPanel42Layout.createSequentialGroup()
                        .addComponent(jLabel75)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jLabel79, javax.swing.GroupLayout.PREFERRED_SIZE, 165, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                        .addComponent(jLabel77, javax.swing.GroupLayout.PREFERRED_SIZE, 97, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                        .addComponent(jLabel80, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)))
                .addContainerGap())
        );
        jPanel42Layout.setVerticalGroup(
            jPanel42Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel42Layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(jPanel42Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel75)
                    .addComponent(jLabel77)
                    .addComponent(jLabel79)
                    .addComponent(jLabel80))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jScrollPane3, javax.swing.GroupLayout.DEFAULT_SIZE, 327, Short.MAX_VALUE)
                .addContainerGap())
        );

        jPanel19.add(jPanel42, java.awt.BorderLayout.CENTER);

        jPanel40.add(jPanel19, java.awt.BorderLayout.PAGE_START);

        jPanel24.setBackground(new java.awt.Color(0, 0, 0));
        jPanel24.setPreferredSize(new java.awt.Dimension(450, 200));

        jButton5.setText("Full Payment");
        jButton5.setBackground(new java.awt.Color(0, 153, 51));
        jButton5.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jButton5.setForeground(new java.awt.Color(255, 255, 255));
        jButton5.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton5ActionPerformed(evt);
            }
        });

        jButton7.setText("Advance Payment");
        jButton7.setBackground(new java.awt.Color(0, 102, 255));
        jButton7.setFont(new java.awt.Font("Segoe UI Variable", 1, 22)); // NOI18N
        jButton7.setForeground(new java.awt.Color(255, 255, 255));
        jButton7.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton7ActionPerformed(evt);
            }
        });

        jLabel22.setText("Subtotal");
        jLabel22.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel22.setForeground(new java.awt.Color(255, 255, 255));

        jLabel23.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel23.setText("Rs. 0.00");
        jLabel23.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel23.setForeground(new java.awt.Color(255, 255, 255));

        jLabel24.setText("Additional Service Charges");
        jLabel24.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel24.setForeground(new java.awt.Color(255, 255, 255));

        jLabel25.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel25.setText("+ 10%");
        jLabel25.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel25.setForeground(new java.awt.Color(255, 255, 255));

        jLabel57.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel57.setText("Rs. 0.00");
        jLabel57.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel57.setForeground(new java.awt.Color(255, 255, 255));

        jLabel58.setText("Total");
        jLabel58.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel58.setForeground(new java.awt.Color(255, 255, 255));

        jLabel60.setText("Money Given");
        jLabel60.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel60.setForeground(new java.awt.Color(255, 255, 255));

        jLabel61.setText("Balance");
        jLabel61.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel61.setForeground(new java.awt.Color(255, 255, 255));

        jLabel62.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel62.setText("- Rs. 0.00");
        jLabel62.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel62.setForeground(new java.awt.Color(255, 255, 255));

        jFormattedTextField1.setFormatterFactory(new javax.swing.text.DefaultFormatterFactory(new javax.swing.text.NumberFormatter(new java.text.DecimalFormat("#,###.00"))));
        jFormattedTextField1.setHorizontalAlignment(javax.swing.JTextField.TRAILING);
        jFormattedTextField1.setText("0.00");
        jFormattedTextField1.setFont(new java.awt.Font("Segoe UI Variable", 0, 18)); // NOI18N
        jFormattedTextField1.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jFormattedTextField1ActionPerformed(evt);
            }
        });
        jFormattedTextField1.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) {
                jFormattedTextField1KeyReleased(evt);
            }
        });

        jLabel59.setText("Advanced amount");
        jLabel59.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel59.setForeground(new java.awt.Color(255, 255, 255));

        jLabel76.setHorizontalAlignment(javax.swing.SwingConstants.RIGHT);
        jLabel76.setText("Rs. 0.00");
        jLabel76.setFont(new java.awt.Font("Segoe UI Variable", 1, 18)); // NOI18N
        jLabel76.setForeground(new java.awt.Color(255, 255, 255));

        jButton23.setBackground(new java.awt.Color(153, 0, 0));
        jButton23.setFont(new java.awt.Font("Segoe UI Emoji", 1, 21)); // NOI18N
        jButton23.setForeground(new java.awt.Color(255, 255, 255));
        jButton23.setText("📄 Make a Quatation");
        jButton23.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                jButton23ActionPerformed(evt);
            }
        });

        javax.swing.GroupLayout jPanel24Layout = new javax.swing.GroupLayout(jPanel24);
        jPanel24.setLayout(jPanel24Layout);
        jPanel24Layout.setHorizontalGroup(
            jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(jPanel24Layout.createSequentialGroup()
                .addGap(49, 49, 49)
                .addGroup(jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jButton23, javax.swing.GroupLayout.PREFERRED_SIZE, 399, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addGroup(jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel24Layout.createSequentialGroup()
                            .addComponent(jLabel59, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jLabel76, javax.swing.GroupLayout.PREFERRED_SIZE, 169, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel24Layout.createSequentialGroup()
                            .addComponent(jLabel22, javax.swing.GroupLayout.PREFERRED_SIZE, 136, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jLabel23, javax.swing.GroupLayout.PREFERRED_SIZE, 214, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addComponent(jButton7, javax.swing.GroupLayout.PREFERRED_SIZE, 399, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addComponent(jButton5, javax.swing.GroupLayout.PREFERRED_SIZE, 399, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGroup(jPanel24Layout.createSequentialGroup()
                            .addComponent(jLabel24, javax.swing.GroupLayout.PREFERRED_SIZE, 270, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addGap(18, 18, Short.MAX_VALUE)
                            .addComponent(jLabel25, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                        .addGroup(jPanel24Layout.createSequentialGroup()
                            .addComponent(jLabel58, javax.swing.GroupLayout.PREFERRED_SIZE, 103, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jLabel57, javax.swing.GroupLayout.PREFERRED_SIZE, 214, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel24Layout.createSequentialGroup()
                            .addComponent(jLabel60, javax.swing.GroupLayout.PREFERRED_SIZE, 175, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jFormattedTextField1, javax.swing.GroupLayout.PREFERRED_SIZE, 164, javax.swing.GroupLayout.PREFERRED_SIZE))
                        .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel24Layout.createSequentialGroup()
                            .addComponent(jLabel61, javax.swing.GroupLayout.PREFERRED_SIZE, 144, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                            .addComponent(jLabel62, javax.swing.GroupLayout.PREFERRED_SIZE, 214, javax.swing.GroupLayout.PREFERRED_SIZE))))
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        jPanel24Layout.setVerticalGroup(
            jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, jPanel24Layout.createSequentialGroup()
                .addContainerGap(53, Short.MAX_VALUE)
                .addGroup(jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel22)
                    .addComponent(jLabel23))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel24)
                    .addComponent(jLabel25))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel58)
                    .addComponent(jLabel57))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel59)
                    .addComponent(jLabel76))
                .addGap(8, 8, 8)
                .addGroup(jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING, false)
                    .addComponent(jFormattedTextField1)
                    .addComponent(jLabel60, javax.swing.GroupLayout.PREFERRED_SIZE, 33, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(jPanel24Layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(jLabel61)
                    .addComponent(jLabel62))
                .addGap(25, 25, 25)
                .addComponent(jButton5, javax.swing.GroupLayout.PREFERRED_SIZE, 46, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(jButton7, javax.swing.GroupLayout.PREFERRED_SIZE, 46, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addComponent(jButton23, javax.swing.GroupLayout.PREFERRED_SIZE, 47, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(27, 27, 27))
        );

        jPanel40.add(jPanel24, java.awt.BorderLayout.CENTER);

        jPanel6.add(jPanel40, java.awt.BorderLayout.LINE_END);

        jTabbedPane1.addTab("", jPanel6);

        jPanel4.add(jTabbedPane1, java.awt.BorderLayout.CENTER);
        jTabbedPane1.getAccessibleContext().setAccessibleName("tab1");

        jPanel1.add(jPanel4, java.awt.BorderLayout.CENTER);

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addComponent(jPanel1, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
        );

        pack();
        setLocationRelativeTo(null);
    }// </editor-fold>//GEN-END:initComponents

    private void jLabel3AncestorAdded(javax.swing.event.AncestorEvent evt) {//GEN-FIRST:event_jLabel3AncestorAdded
        // TODO add your handling code here:

    }//GEN-LAST:event_jLabel3AncestorAdded

    private void jLabel3MouseClicked(java.awt.event.MouseEvent evt) {//GEN-FIRST:event_jLabel3MouseClicked
        // TODO add your handling code here:
        AdminLogin adminLogin = new AdminLogin();
        adminLogin.setVisible(true);
        this.dispose();
    }//GEN-LAST:event_jLabel3MouseClicked

    private void jButton2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton2ActionPerformed
        // TODO add your handling code here:
        loadDashboardStats();
        jLabel1.setText("Dashboard");
        jTabbedPane1.setSelectedIndex(0);
    }//GEN-LAST:event_jButton2ActionPerformed

    private void jButton1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton1ActionPerformed
        // TODO add your handling code here:
        jTabbedPane1.setSelectedIndex(3);
        jLabel1.setText("Invoice");
    }//GEN-LAST:event_jButton1ActionPerformed

    private void jButton4ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton4ActionPerformed
        // TODO add your handling code here:
        jTabbedPane1.setSelectedIndex(2);
        jTextField2.setText("");
        loadDailySales();
        jLabel1.setText("Daily Sales");
    }//GEN-LAST:event_jButton4ActionPerformed

    private void jButton6ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton6ActionPerformed
        // TODO add your handling code here:
//        jTabbedPane1.setSelectedIndex(4);
        jTabbedPane1.setSelectedIndex(1);
        loadAllInvoices();
        jLabel1.setText("All Sales");
    }//GEN-LAST:event_jButton6ActionPerformed

    private void jButton9ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton9ActionPerformed
        // TODO add your handling code here:
        jTabbedPane1.setSelectedIndex(3);
        jLabel1.setText("Invoice");
    }//GEN-LAST:event_jButton9ActionPerformed

    private void jButton17ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton17ActionPerformed
        // TODO add your handling code here:
        jTabbedPane1.setSelectedIndex(3);
        jLabel1.setText("Invoice");
    }//GEN-LAST:event_jButton17ActionPerformed

    private void jTextField5KeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_jTextField5KeyReleased
        // TODO add your handling code here:
    }//GEN-LAST:event_jTextField5KeyReleased

    private void jButton16ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton16ActionPerformed
        String selectedCategory = (String) jComboBox3.getSelectedItem();
        String searchText = jTextField5.getText().trim();
        populateMenuItems(selectedCategory, searchText);
    }//GEN-LAST:event_jButton16ActionPerformed

    private void jComboBox3ItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_jComboBox3ItemStateChanged

    }//GEN-LAST:event_jComboBox3ItemStateChanged

    private void jFormattedTextField1KeyReleased(java.awt.event.KeyEvent evt) {//GEN-FIRST:event_jFormattedTextField1KeyReleased
        // Update balance based on money given
        try {
            double moneyGiven = Double.parseDouble(jFormattedTextField1.getText().replace(",", ""));
            double total = Double.parseDouble(jLabel57.getText().replace("Rs. ", "").replace(",", ""));
            double balance = moneyGiven - total;
            jLabel62.setText("Rs. " + String.format("%.2f", balance));
        } catch (NumberFormatException e) {
            jLabel62.setText("- Rs. 0.00");
        }
    }//GEN-LAST:event_jFormattedTextField1KeyReleased

    private void jButton19ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton19ActionPerformed
//        new AddNewCustomer(this).setVisible(true);
        if (selectedInvoiceId != -1) {
            resetInvoiceUIAndState();
        }
        AddNewCustomer addNewCustomer = new AddNewCustomer(this);
        addNewCustomer.setVisible(true);

    }//GEN-LAST:event_jButton19ActionPerformed

    private void jButton21ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton21ActionPerformed
        new SelectAdvancedCustomers(this).setVisible(true);
    }//GEN-LAST:event_jButton21ActionPerformed

    private void jButton7ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton7ActionPerformed
        // Advance Payment
        if (selectedCustomerId <= 0) {
            JOptionPane.showMessageDialog(this, "Select a customer first.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (jFormattedTextField1.getText().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Enter valid advance amount.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        double advanceAmount = Double.parseDouble(jFormattedTextField1.getText().replace(",", ""));
        if (advanceAmount <= 0) {
            JOptionPane.showMessageDialog(this, "Enter valid advance amount.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        int invoiceId = saveInvoice(true, advanceAmount);
        if (invoiceId > 0) {
            selectedInvoiceId = invoiceId;
            savePayment(invoiceId, advanceAmount, "Advance Payment");
            printInvoice(invoiceId); // Assume Jasper setup
            JOptionPane.showMessageDialog(this, "Advance payment saved!", "Success", JOptionPane.INFORMATION_MESSAGE);
            resetInvoiceUIAndState();
        }
    }//GEN-LAST:event_jButton7ActionPerformed

    private void jButton5ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton5ActionPerformed
        // Full Payment
        if (selectedCustomerId <= 0) {
            JOptionPane.showMessageDialog(this, "Select a customer first.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        double paymentAmount = Double.parseDouble(jFormattedTextField1.getText().replace(",", ""));
        double total = Double.parseDouble(jLabel57.getText().replace("Rs. ", "").replace(",", ""));
        double balance = Double.parseDouble(jLabel62.getText().replace("Rs. ", "").replace(",", ""));
        if (paymentAmount < balance) {
            JOptionPane.showMessageDialog(this, "Insufficient payment.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (selectedInvoiceId > 0) {
            // Update existing invoice to Fully Paid
            String sql = "UPDATE invoices SET payment_status_id = 2, total_amount = ? WHERE invoice_id = ?";
            List<Object> params = Arrays.asList(total, selectedInvoiceId);
            try {
                int rows = MySQL.executeUpdate(sql, params);
                if (rows > 0) {
                    // Add payment record (including new amount)
                    saveInvoiceItems(selectedInvoiceId, true);
                    saveRoomAndServiceItems(selectedInvoiceId);
                    savePayment(selectedInvoiceId, paymentAmount, "Full Payment");
                    printInvoice(selectedInvoiceId);
                    JOptionPane.showMessageDialog(this, "Full payment completed! Invoice updated.", "Success", JOptionPane.INFORMATION_MESSAGE);
                    clearInvoiceDetails(); // Reset UI
                    resetInvoiceUIAndState();
                    selectedInvoiceId = -1;
                    jButton7.setEnabled(true); // Re-enable Advance button
                } else {
                    JOptionPane.showMessageDialog(this, "Failed to update invoice.", "Error", JOptionPane.ERROR_MESSAGE);
                }
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(this, "Error updating invoice: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        } else {
            // New invoice for full payment
            int invoiceId = saveInvoice(false, paymentAmount);
            if (invoiceId > 0) {
                selectedInvoiceId = invoiceId;
                savePayment(invoiceId, paymentAmount, "Full Payment");
                printInvoice(invoiceId);
                JOptionPane.showMessageDialog(this, "Full payment completed!", "Success", JOptionPane.INFORMATION_MESSAGE);
            }
        }
    }//GEN-LAST:event_jButton5ActionPerformed

    private void jButton8ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton8ActionPerformed
        // Add room
        if (!datesSet) {
            JOptionPane.showMessageDialog(this, "Set dates first.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        String room = (String) jComboBox2.getSelectedItem();
        if (room.equals("Select Room Type")) {
            return;
        }

        int typeId = Integer.parseInt(room.split(":")[1]);
        String typeName = room.split(":")[0];
        int qty = (Integer) jSpinner1.getValue();
        double unitPrice = getRoomPrice(typeId);
        double total = unitPrice * qty * getDurationDays();

        addOrUpdateTableRow("Room", room, qty, unitPrice, total, typeId);

    }//GEN-LAST:event_jButton8ActionPerformed

    private void jButton18ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton18ActionPerformed
        // Add pool (hardcoded)
        if (!datesSet) {
            JOptionPane.showMessageDialog(this, "Set dates first.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        int persons = (Integer) jSpinner2.getValue();
        Number hvalue = (Number) jSpinner3.getValue();
        double hours = hvalue.doubleValue();
        double unitPrice = 500.0; // Hardcoded pool price per person per hour
        double total = unitPrice * persons * hours;

        addOrUpdateTableRow("Service", "Pool Access", persons, unitPrice * hours, total, 1);
    }//GEN-LAST:event_jButton18ActionPerformed

    private void jButton20ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton20ActionPerformed
        // Set Dates
        checkInDate = datePicker3.getDate();
        checkOutDate = datePicker4.getDate();
        if (checkInDate == null || checkOutDate == null || checkOutDate.isBefore(checkInDate)) {
            JOptionPane.showMessageDialog(this, "Invalid dates.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        datesSet = true;
        datePicker3.setEnabled(false);
        datePicker4.setEnabled(false);
        jButton20.setVisible(false);
        jButton22.setVisible(true);
    }//GEN-LAST:event_jButton20ActionPerformed

    private void jButton22ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton22ActionPerformed
        // Change Dates
        datesSet = false;
        datePicker3.setEnabled(true);
        datePicker4.setEnabled(true);
        jButton20.setVisible(true);
        jButton22.setVisible(false);
        // Clear rooms from table
        DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
        for (int i = model.getRowCount() - 1; i >= 0; i--) {
            if ("Room".equals(model.getValueAt(i, 0))) {
                model.removeRow(i);
            }
        }
        updateTotals();
    }//GEN-LAST:event_jButton22ActionPerformed

    private void jComboBox2ItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_jComboBox2ItemStateChanged

    }//GEN-LAST:event_jComboBox2ItemStateChanged

    private void jSpinner1StateChanged(javax.swing.event.ChangeEvent evt) {//GEN-FIRST:event_jSpinner1StateChanged
        updateRoomPriceLabel();
    }//GEN-LAST:event_jSpinner1StateChanged

    private void jComboBox3ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jComboBox3ActionPerformed
        String selectedCategory = (String) jComboBox3.getSelectedItem();
        String searchText = jTextField5.getText().trim();
        populateMenuItems(selectedCategory, searchText);
    }//GEN-LAST:event_jComboBox3ActionPerformed

    private void jComboBox2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jComboBox2ActionPerformed
        updateRoomPriceLabel();
    }//GEN-LAST:event_jComboBox2ActionPerformed

    private void jButton12ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton12ActionPerformed
        loadDailySales();
    }//GEN-LAST:event_jButton12ActionPerformed

    private void jFormattedTextField1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jFormattedTextField1ActionPerformed
        // TODO add your handling code here:
    }//GEN-LAST:event_jFormattedTextField1ActionPerformed

    private void jButton23ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton23ActionPerformed
        //make a quatation
        try {
            DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
            if (model.getRowCount() == 0) {
                JOptionPane.showMessageDialog(this, "Add at least one item.", "Quotation", JOptionPane.WARNING_MESSAGE);
                return;
            }

            // -------------------------------------------------
            // 1. Get selected customer ID
            // -------------------------------------------------
            if (selectedCustomerId <= 0) {
                JOptionPane.showMessageDialog(this, "Please select a customer.", "Missing Customer", JOptionPane.WARNING_MESSAGE);
                return;
            }

            // -------------------------------------------------
            // 2. Fetch customer details from DB (like invoice)
            // -------------------------------------------------
            String customerName = "N/A";
            String phone = "N/A";
            String email = "N/A";
            String address = "N/A";
            String nic = "N/A";

            String sql = "SELECT nic, full_name, phone, email, address FROM customers WHERE customer_id = ?";
            List<Object> param = Arrays.asList(selectedCustomerId);

            try {
                ResultSet rs = MySQL.executeSelect(sql, param);
                if (rs.next()) {
                    nic = nz(rs.getString("nic"));
                    customerName = nz(rs.getString("full_name"));
                    phone = nz(rs.getString("phone"));
                    email = nz(rs.getString("email"));
                    address = nz(rs.getString("address"));
                }
            } catch (Exception ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(this, "Error loading customer: " + ex.getMessage(), "DB Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            // -------------------------------------------------
            // 3. Build items from jTable3
            // -------------------------------------------------
            List<InvoiceItemBean> items = new ArrayList<>();
            double subTotal = 0.0;
            boolean hasRoom = false;

            LocalDate checkIn = datePicker3.getDate();   // from your UI
            LocalDate checkOut = datePicker4.getDate();
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
            String rentPeriod = "N/A";
            int durationDays = 0;
            if (checkIn != null && checkOut != null) {

                rentPeriod = checkIn.format(formatter) + " TO " + checkOut.format(formatter);

// Correct day difference calculation
                durationDays = (int) ChronoUnit.DAYS.between(checkIn, checkOut);
                if (durationDays < 1) {
                    durationDays = 1;
                }
                if (durationDays < 1) {
                    durationDays = 1;
                }
            }

            for (int r = 0; r < model.getRowCount(); r++) {
                String type = ((String) model.getValueAt(r, 0)).toUpperCase();
                String desc = (String) model.getValueAt(r, 1);
                double qty = ((Number) model.getValueAt(r, 2)).doubleValue();
                double unit = ((Number) model.getValueAt(r, 3)).doubleValue();
                double line = ((Number) model.getValueAt(r, 4)).doubleValue();

                if ("ROOM".equals(type)) {
                    hasRoom = true;
                }

                // title field not needed — set desc in both if your Jasper template expects it
                items.add(new InvoiceItemBean(type, desc, desc, qty, unit, line, null));
                subTotal += line;
            }

            // -------------------------------------------------
            // 4. Service charge + add as line
            // -------------------------------------------------
//            double serviceCharge = subTotal * 0.10;
//            double grandTotal = subTotal + serviceCharge;
//            items.add(new InvoiceItemBean("CHARGE", "Service Charge (10%)", "", 1, serviceCharge, serviceCharge, null));
            // -------------------------------------------------
            // 5. Order items
            // -------------------------------------------------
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

            // -------------------------------------------------
            // 6. Quotation header
            // -------------------------------------------------
            String quotationNo = "QUO-" + System.currentTimeMillis();
            String genDate = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
            String subTotalStr = "Rs." + subTotal;

            // -------------------------------------------------
            // 7. Jasper Parameters (full customer info)
            // -------------------------------------------------
            Map<String, Object> params = new HashMap<>();
            params.put("QuoNo", quotationNo);
            params.put("generatedDate", genDate);
            params.put("paymentStatus", "Quotation");
            params.put("customerName", customerName);
            params.put("nic", nic);
            params.put("phone", phone);
            params.put("email", email);
//            params.put("address", address);
            params.put("rent_period", rentPeriod);
            params.put("duration_days", String.valueOf(durationDays) + " day(s)");

            params.put("subTotal", subTotalStr);
//            params.put("serviceCharge", serviceCharge);
//            params.put("totalAmount", grandTotal);
//            params.put("totalPaid", 0.0);
//            params.put("balanceDue", grandTotal);

            JRBeanCollectionDataSource ds = new JRBeanCollectionDataSource(items);
// -------------------------------------------------
// 8. Generate Report
// -------------------------------------------------
            JasperReport jasperReport = JasperCompileManager.compileReport("src/Reports/hr_qua.jrxml");
            JasperPrint jasperPrint = JasperFillManager.fillReport(jasperReport, params, ds);

// Preview before saving
            JasperViewer.viewReport(jasperPrint, false);

// -------------------------------------------------
// 9. Let user select save location
// -------------------------------------------------
            JFileChooser fileChooser = new JFileChooser();
            fileChooser.setDialogTitle("Save Quotation As");

// Default file name suggestion
            fileChooser.setSelectedFile(new File("Quotation_" + quotationNo + "_" + phone + ".pdf"));

// Show dialog
            int userSelection = fileChooser.showSaveDialog(this);

            if (userSelection == JFileChooser.APPROVE_OPTION) {
                File fileToSave = fileChooser.getSelectedFile();

                // Ensure .pdf extension
                String filePath = fileToSave.getAbsolutePath();
                if (!filePath.toLowerCase().endsWith(".pdf")) {
                    filePath += ".pdf";
                }

                try {
                    // Export the PDF
                    JRPdfExporter exporter = new JRPdfExporter();
                    exporter.setExporterInput(new SimpleExporterInput(jasperPrint));
                    exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(filePath));
                    exporter.exportReport();

                    JOptionPane.showMessageDialog(this,
                            "Quotation saved successfully:\n" + filePath,
                            "Success",
                            JOptionPane.INFORMATION_MESSAGE);

                } catch (Exception e) {
                    e.printStackTrace();
                    JOptionPane.showMessageDialog(this,
                            "Error saving quotation: " + e.getMessage(),
                            "Export Error",
                            JOptionPane.ERROR_MESSAGE);
                }
            } else {
                JOptionPane.showMessageDialog(this,
                        "Quotation saving was cancelled.",
                        "Cancelled",
                        JOptionPane.WARNING_MESSAGE);
            }

            // -------------------------------------------------
            // 10. Console Preview
            // -------------------------------------------------
            resetInvoiceUIAndState();
            printQuotationConsolePreview(quotationNo, genDate, customerName, phone, email, address, nic,
                    rentPeriod, durationDays, items, subTotal);

        } catch (Exception ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }//GEN-LAST:event_jButton23ActionPerformed

    private void jButton10ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jButton10ActionPerformed
        // TODO add your handling code here:
        loadAllInvoices();
    }//GEN-LAST:event_jButton10ActionPerformed

    private void jComboBox4ItemStateChanged(java.awt.event.ItemEvent evt) {//GEN-FIRST:event_jComboBox4ItemStateChanged
        if (evt.getStateChange() == ItemEvent.SELECTED) {
            loadAllInvoices();
        }
    }//GEN-LAST:event_jComboBox4ItemStateChanged

    //test
    private void printQuotationConsolePreview(String quotationNo, String genDate,
            String name, String phone, String email, String address, String nic,
            String rentPeriod, int durationDays,
            List<InvoiceItemBean> items, double subTotal) {

        System.out.println("================================================================");
        System.out.println("                         HotelRo                                ");
        System.out.println("                123 Beach Road, Colombo, Sri Lanka              ");
        System.out.println("           Tel: +94 11 234 5678 | Email: info@hotelro.lk        ");
        System.out.println("================================================================");

        System.out.println("QUOTATION NO   : " + quotationNo);
        System.out.println("DATE           : " + genDate);
        System.out.println("---------------------------------------------------------------");

        System.out.println("CUSTOMER DETAILS");
        System.out.println("---------------------------------------------------------------");
        System.out.println("Name        : " + name);
        System.out.println("NIC         : " + nic);
        System.out.println("Phone       : " + phone);
        System.out.println("Email       : " + email);
        System.out.println("Address     : " + address);
        System.out.println();

        if (!"N/A".equals(rentPeriod)) {
            System.out.println("RENT PERIOD");
            System.out.println("---------------------------------------------------------------");
            System.out.println("Rent Period : " + rentPeriod);
            System.out.println("Duration    : " + durationDays + " Days");
            System.out.println("---------------------------------------------------------------");
        }

        System.out.println("ITEMS");
        System.out.println("---------------------------------------------------------------");
        System.out.printf("%-8s %-30s %-28s %-6s %-12s%n", "| TYPE", "TITLE", "DESCRIPTION", "QTY", "LINE TOTAL");
        System.out.println("---------------------------------------------------------------");
        for (InvoiceItemBean it : items) {
            System.out.printf("%-8s %-30s %-28s %-6s %-12s%n",
                    "|" + it.getType(),
                    safePad(it.getTitle(), 30),
                    safePad(it.getDescription(), 28),
                    it.getQty() == (long) it.getQty() ? String.valueOf((long) it.getQty()) : String.valueOf(it.getQty()),
                    MONEY.format(it.getLineTotal()));
        }
        System.out.println("---------------------------------------------------------------");
        System.out.println("SUBTOTAL:                                     " + MONEY.format(subTotal));
//        System.out.println("SERVICE CHARGE:                               " + MONEY.format(serviceCharge));
        System.out.println("---------------------------------------------------------------");

//        System.out.println("SUMMARY");
//        System.out.println("---------------------------------------------------------------");
//        System.out.println("TOTAL :                                       " + MONEY.format(grandTotal));
        System.out.println("---------------------------------------------------------------");

        System.out.println("================================================================");
        System.out.println("                *** END OF QUOTATION ***                       ");
        System.out.println("================================================================");
    }

    // Modify addToOrder to pass variantId correctly
    private void addToOrder(int foodId, int variantId, String foodName, String variantName, double price) {
        addOrUpdateTableRow("Food", foodName + " (" + variantName + ")", 1, price, price, variantId);
    }

    // Update addOrUpdateTableRow to accept variantId
    private void addOrUpdateTableRow(String itemType, String description, int qty, double unitPrice, double total, int variantId) {
        DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
        for (int i = 0; i < model.getRowCount(); i++) {
            if (model.getValueAt(i, 0).equals(itemType) && model.getValueAt(i, 1).equals(description)) {
                int currentQty = (Integer) model.getValueAt(i, 2);
                model.setValueAt(currentQty + qty, i, 2);
                model.setValueAt((currentQty + qty) * unitPrice, i, 4);
                updateTotals();
                // Store variantId in a custom data structure or hidden column if needed
                return;
            }
        }
        model.addRow(new Object[]{itemType, description, qty, unitPrice, total, variantId});
        updateTotals();
    }

    private void removeItem() {
        int row = jTable3.getSelectedRow();
        if (row >= 0) {
            int confirm = JOptionPane.showConfirmDialog(this, "Remove this item?", "Confirm", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
                model.removeRow(row);
                updateTotals();
            }
        }
    }

    private int getDurationDays() {
        if (checkInDate == null || checkOutDate == null) {
            return 1; // or 0 if you want to force them to select valid dates
        }
        long nights = ChronoUnit.DAYS.between(checkInDate, checkOutDate); // +1 for full duration normaly gets nights
        return (int) nights;
    }

    private double getRoomPrice(int typeId) {
        String sql = "SELECT base_price FROM room_types WHERE type_id = ?";
        List<Object> params = Arrays.asList(typeId);
        try {
            ResultSet rs = MySQL.executeSelect(sql, params);
            if (rs.next()) {
                return rs.getDouble("base_price");
            }
            rs.close();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error fetching room price: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
        return 0.0;
    }

    private void updateTotals() {
        DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
        subtotal = 0.0;
        for (int i = 0; i < model.getRowCount(); i++) {
            subtotal += (Double) model.getValueAt(i, 4);
        }
        jLabel23.setText("Rs. " + String.format("%.2f", subtotal));

        additional = subtotal * 0.10; // Always show additional 10% in summary
        jLabel25.setText("+ 10% (" + String.format("%.2f", additional) + ")");

        double total = subtotal + additional;
        jLabel57.setText("Rs. " + String.format("%.2f", total));

        advance = getAdvanceAmount();
        jLabel76.setText("Rs. " + String.format("%.2f", advance));

        double balance = total - advance;
        jLabel62.setText("Rs. " + String.format("%.2f", balance));
    }

    private void updateBalance() {
        double enteredAmount = 0.0;
        try {
            enteredAmount = Double.parseDouble(jFormattedTextField1.getText().replace(",", ""));
        } catch (NumberFormatException e) {
            jLabel62.setText("Rs. 0.00");
            return;
        }

        double totalWithAdditional = Double.parseDouble(jLabel57.getText().replace("Rs. ", "").replace(",", ""));
        double newAdvance = initialAdvance + enteredAmount; // Add new payment to initial advance
        double balance = totalWithAdditional - newAdvance;
        jLabel62.setText("Rs. " + String.format("%.2f", balance));
    }

    private double getAdvanceAmount() {
        if (selectedInvoiceId <= 0) {
            return 0.0;
        }
        String sql = "SELECT SUM(amount) AS advance FROM payments WHERE invoices_invoice_id = ?";
        List<Object> params = Arrays.asList(selectedInvoiceId);
        try {
            ResultSet rs = MySQL.executeSelect(sql, params);
            if (rs.next()) {
                return rs.getDouble("advance");
            }
            rs.close();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error fetching advance: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
        return 0.0;
    }

    private int saveInvoice(boolean isAdvance, double amount) {
        String invoiceNo = "INV-" + System.currentTimeMillis();
        double total = isAdvance ? amount : subtotal + additional; // Use entered amount for advance, full amount for full payment
        int paymentStatusId = isAdvance ? 1 : 2;

        int roomRentId = getRoomRentId();
        int serviceBookingId = getServiceBookingId();

        String sql = "INSERT INTO invoices (invoice_no, customer_id, room_rent_id, total_amount, payment_status_id, service_bookings_id) VALUES (?, ?, ?, ?, ?, ?)";
        List<Object> params = Arrays.asList(invoiceNo, selectedCustomerId, roomRentId == -1 ? null : roomRentId, total, paymentStatusId, serviceBookingId == -1 ? null : serviceBookingId);

        try {
            int rows = MySQL.executeUpdate(sql, params);
            if (rows > 0) {
                ResultSet rs = MySQL.execute("SELECT LAST_INSERT_ID() AS invoice_id");
                if (rs.next()) {
                    int invoiceId = rs.getInt("invoice_id");
                    rs.close();
                    saveInvoiceItems(invoiceId, false);
                    return invoiceId;
                }
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error saving invoice: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
        return -1;
    }

    private int getRoomRentId() {
        if (!datesSet || checkInDate == null || checkOutDate == null) {
            return -1; // Indicate no rent yet
        }
        DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
        boolean hasRooms = false;
        double roomTotal = 0.0;

        for (int i = 0; i < model.getRowCount(); i++) {
            if ("Room".equals(model.getValueAt(i, 0))) {
                hasRooms = true;
                break;
            }
        }
        if (!hasRooms) {
            return -1; // No rooms, no rent ID needed
        } else {
            for (int i = 0; i < model.getRowCount(); i++) {
                String itemType = (String) model.getValueAt(i, 0);
                if ("Room".equals(itemType)) {
                    Double lineTotal = (Double) model.getValueAt(i, 4); // Column 4 = Total Price
                    if (lineTotal != null) {
                        roomTotal += lineTotal;
                    }
                }
            }
        }

        String sql = "INSERT INTO room_rent (customer_id, rent_start, rent_end, duration_days, total_amount) VALUES (?, ?, ?, ?, ?)";
        List<Object> params = Arrays.asList(selectedCustomerId, checkInDate,
                checkOutDate, getDurationDays(), roomTotal); // Total from rooms only
        try {
            int rows = MySQL.executeUpdate(sql, params);
            if (rows > 0) {
                ResultSet rs = MySQL.execute("SELECT LAST_INSERT_ID() AS rent_id");
                if (rs.next()) {
                    int rentId = rs.getInt("rent_id");
                    rs.close();
                    // Save room items
                    for (int i = 0; i < model.getRowCount(); i++) {
                        if ("Room".equals(model.getValueAt(i, 0))) {
                            String roomDesc = (String) model.getValueAt(i, 1);
                            String[] parts = roomDesc.split(" x ");
                            int typeId = Integer.parseInt(parts[0].split(":")[1]); // Extract typeId directly
                            String roomSql = "SELECT room_id FROM rooms WHERE type_id = ? LIMIT 1";
                            ResultSet roomRs = MySQL.executeSelect(roomSql, Arrays.asList(typeId));
                            if (roomRs.next()) {
                                int roomId = roomRs.getInt("room_id");
                                roomRs.close();
                                String itemSql = "INSERT INTO room_rent_items (qty, rooms_room_id, room_rent_rent_id) VALUES (?, ?, ?)";
                                List<Object> itemParams = Arrays.asList((Integer) model.getValueAt(i, 2), roomId, rentId);
                                MySQL.executeUpdate(itemSql, itemParams);
                            }
                        }
                    }
                    return rentId;
                }
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error creating room rent: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
        return -1;
    }

    private int getServiceBookingId() {
        if (!datesSet || checkInDate == null || checkOutDate == null) {
            return -1; // Indicate no booking yet
        }
        DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
        boolean hasServices = false;
        for (int i = 0; i < model.getRowCount(); i++) {
            if ("Service".equals(model.getValueAt(i, 0))) {
                hasServices = true;
                break;
            }
        }
        if (!hasServices) {
            return -1; // No services, no booking ID needed
        }

        // Hardcoded pool service
        Number personsVal = (Number) jSpinner2.getValue();
        Number hoursVal = (Number) jSpinner3.getValue();

        int persons = personsVal.intValue();
        int hours = hoursVal.intValue();

        double total = 500.0 * persons * hours; // Hardcoded pool price
        String sql = "INSERT INTO service_bookings (hours, persons, total, services_service_id) VALUES (?, ?, ?, 1)"; // 1 for pool
        List<Object> params = Arrays.asList(hours, persons, total);
        try {
            int rows = MySQL.executeUpdate(sql, params);
            if (rows > 0) {
                ResultSet rs = MySQL.execute("SELECT LAST_INSERT_ID() AS booking_id");
                if (rs.next()) {
                    int bookingId = rs.getInt("booking_id");
                    rs.close();
                    return bookingId;
                }
            }
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error creating service booking: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
        return -1;
    }

    //update items for advance to full payment
    // Update saveInvoiceItems to handle food_variant_id correctly
    private void saveInvoiceItems(int invoiceId, boolean atf) {
        if (atf) {
            String sql1 = "DELETE FROM invoice_items WHERE invoice_id = ?";
            List<Object> params = Arrays.asList(invoiceId);
            try {
                MySQL.executeUpdate(sql1, params);
            } catch (SQLException e) {
                e.printStackTrace();
            }
        }

        DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
        for (int i = 0; i < model.getRowCount(); i++) {
            String itemType = (String) model.getValueAt(i, 0);
            if (!"Food".equals(itemType)) {
                continue; // Skip non-food items
            }
            int foodVariantId = (Integer) model.getValueAt(i, 5); // From hidden column
            if (foodVariantId <= 0) {
                JOptionPane.showMessageDialog(this, "Invalid food variant for item: " + model.getValueAt(i, 1), "Error", JOptionPane.ERROR_MESSAGE);
                continue;
            }
            String desc = (String) model.getValueAt(i, 1);
            int qty = (Integer) model.getValueAt(i, 2);
            double unitPrice = (Double) model.getValueAt(i, 3);
            double totalPrice = (Double) model.getValueAt(i, 4);

            String sql = "INSERT INTO invoice_items (invoice_id, item_type, food_variant_id, description, quantity, unit_price, total_price) VALUES (?, ?, ?, ?, ?, ?, ?)";
            List<Object> params = Arrays.asList(invoiceId, itemType, foodVariantId, desc, qty, unitPrice, totalPrice);
            try {
                MySQL.executeUpdate(sql, params);
            } catch (SQLException e) {
                JOptionPane.showMessageDialog(this, "Error saving invoice item: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void saveRoomAndServiceItems(int invoiceId) {
        String sql1 = "SELECT room_rent_id, service_bookings_id FROM invoices WHERE invoice_id = ?";
        List<Object> params = Arrays.asList(invoiceId);
        try {
            ResultSet rs = MySQL.executeSelect(sql1, params);
            Integer roomRentId = null;
            Integer serviceBookingId = null;
            if (rs.next()) {
                roomRentId = rs.getObject("room_rent_id") == null ? null : rs.getInt("room_rent_id");
                serviceBookingId = rs.getObject("service_bookings_id") == null ? null : rs.getInt("service_bookings_id");
            }
            rs.close();

            if (roomRentId != null) {
                String sql2 = "DELETE FROM room_rent_items WHERE room_rent_rent_id = ?";
                List<Object> params2 = Arrays.asList(roomRentId);
                MySQL.executeUpdate(sql2, params2);

                DefaultTableModel model = (DefaultTableModel) jTable3.getModel();

                //re-save room_rent items
                for (int i = 0; i < model.getRowCount(); i++) {
                    if ("Room".equals(model.getValueAt(i, 0))) {
                        String roomDesc = (String) model.getValueAt(i, 1);
                        String[] parts = roomDesc.split(" x ");
                        int typeId = Integer.parseInt(parts[0].split(":")[1]); // Extract typeId directly
                        String roomSql = "SELECT room_id FROM rooms WHERE type_id = ? LIMIT 1";
                        ResultSet roomRs = MySQL.executeSelect(roomSql, Arrays.asList(typeId));
                        if (roomRs.next()) {
                            int roomId = roomRs.getInt("room_id");
                            roomRs.close();
                            String itemSql = "INSERT INTO room_rent_items (qty, rooms_room_id, room_rent_rent_id) VALUES (?, ?, ?)";
                            List<Object> itemParams = Arrays.asList((Integer) model.getValueAt(i, 2), roomId, roomRentId);
                            MySQL.executeUpdate(itemSql, itemParams);
                        }
                    }
                }

            } else {
                roomRentId = getRoomRentId();
                String sql = "UPDATE invoices SET room_rent_id = ? WHERE invoice_id = ?";
                List<Object> params3 = Arrays.asList(roomRentId == -1 ? null : roomRentId, invoiceId);
                MySQL.executeUpdate(sql, params3);
            }

            if (serviceBookingId != null) {
                // Hardcoded pool service
                Number personsVal = (Number) jSpinner2.getValue();
                Number hoursVal = (Number) jSpinner3.getValue();

                int persons = personsVal.intValue();
                int hours = hoursVal.intValue();

                double total = 500.0 * persons * hours; // Hardcoded pool price

                String sql = "UPDATE service_bookings SET hours = ?, persons = ?, total = ?, services_service_id = 1 WHERE id = ?";
                List<Object> params2 = Arrays.asList(hours, persons, total, serviceBookingId);
                MySQL.executeUpdate(sql, params2);
            } else {
                serviceBookingId = getServiceBookingId();
                String sql = "UPDATE invoices SET service_bookings_id = ? WHERE invoice_id = ?";
                List<Object> params3 = Arrays.asList(serviceBookingId == -1 ? null : serviceBookingId, invoiceId);
                MySQL.executeUpdate(sql, params3);
            }

        } catch (SQLException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(this, "Error in room item update: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void savePayment(int invoiceId, double amount, String paymentType) {
        String sql = "INSERT INTO payments (invoices_invoice_id, amount, payment_date, remarks) VALUES (?, ?, ?, ?)";
        List<Object> params = Arrays.asList(invoiceId, amount, new java.sql.Timestamp(System.currentTimeMillis()), paymentType);
        try {
            MySQL.executeUpdate(sql, params);
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error saving payment: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    public void setSelectedCustomer(int customerId, String nic) {
        // Update NIC and invoice ID in UI
        selectedCustomerId = customerId;
        jLabel79.setText(nic); // Update NIC display
        jLabel80.setText("...");
        selectedInvoiceId = -1; // Reset invoice
//        clearInvoiceDetails();
    }

    public void setSelectedInvoice(int customerId, String nic, int invoiceId) {
        jLabel79.setText(nic);
        jLabel80.setText(String.valueOf(invoiceId));
        selectedCustomerId = customerId;
        selectedInvoiceId = invoiceId;
        loadInvoiceDetails(invoiceId);
    }

    private void loadInvoiceDetails(int invoiceId) {
        if (invoiceId <= 0) {
            clearInvoiceDetails();
            return;
        }

        // Load food items from invoice_items
        DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
        model.setRowCount(0);
        String sql = "SELECT ii.item_type, ii.description, ii.quantity, ii.unit_price, ii.total_price, ii.food_variant_id "
                + "FROM invoice_items ii WHERE ii.invoice_id = ?";
        List<Object> params = Arrays.asList(invoiceId);
        try {
            ResultSet rs = MySQL.executeSelect(sql, params);
            while (rs.next()) {
                model.addRow(new Object[]{
                    rs.getString("item_type"),
                    rs.getString("description"),
                    rs.getInt("quantity"),
                    rs.getDouble("unit_price"),
                    rs.getDouble("total_price"),
                    rs.getInt("food_variant_id")
                });
            }
            rs.close();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error loading food items: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }

        // Load rooms from room_rent and room_rent_items
        sql = "SELECT rr.rent_id, rr.rent_start, rr.rent_end, rr.duration_days, rri.qty, r.room_name, rt.type_name,rt.type_id, rt.base_price, rr.total_amount "
                + "FROM room_rent rr "
                + "LEFT JOIN room_rent_items rri ON rr.rent_id = rri.room_rent_rent_id "
                + "LEFT JOIN rooms r ON rri.rooms_room_id = r.room_id "
                + "LEFT JOIN room_types rt ON r.type_id = rt.type_id "
                + "WHERE rr.rent_id = (SELECT room_rent_id FROM invoices WHERE invoice_id = ?)";
        params = Arrays.asList(invoiceId);

        try {
            ResultSet rs = MySQL.executeSelect(sql, params);
            if (rs.next()) {
                checkInDate = rs.getDate("rent_start").toLocalDate();
                checkOutDate = rs.getDate("rent_end").toLocalDate();
                datePicker3.setDate(checkInDate);
                datePicker4.setDate(checkOutDate);
                datesSet = true;
                datePicker3.setEnabled(false);
                datePicker4.setEnabled(false);
                jButton20.setVisible(false);
                jButton22.setVisible(true);

                int qty = rs.getInt("qty");
                double unitPrice = rs.getDouble("base_price");
                double total = rs.getDouble("total_amount");
                String description = rs.getString("type_name") + ":" + rs.getInt("type_id");
                model.addRow(new Object[]{"Room", description, qty, unitPrice, total, 0});
            }
            rs.close();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error loading room details: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }

        // Load services (pool) from service_bookings
        sql = "SELECT sb.hours, sb.persons, sb.total "
                + "FROM service_bookings sb "
                + "WHERE sb.id = (SELECT service_bookings_id FROM invoices WHERE invoice_id = ?)";
        params = Arrays.asList(invoiceId);
        try {
            ResultSet rs = MySQL.executeSelect(sql, params);
            if (rs.next()) {
                int persons = rs.getInt("persons");
                double hours = rs.getDouble("hours");
                double total = rs.getDouble("total");
                String description = "Pool Access (" + persons + " persons, " + hours + " hours)";
                model.addRow(new Object[]{"Service", description, persons, 500.0 * hours, total, 0});
                jSpinner2.setValue(persons);
                jSpinner3.setValue(hours);
            }
            rs.close();
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(this, "Error loading service details: " + e.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }

        // Update totals and initial advance
        updateTotals();
        initialAdvance = getAdvanceAmount(); // Store initial advance
        jLabel76.setText("Rs. " + String.format("%.2f", initialAdvance));
        double totalWithAdditional = Double.parseDouble(jLabel57.getText().replace("Rs. ", "").replace(",", ""));
        double balance = totalWithAdditional - initialAdvance;
        jLabel62.setText("Rs. " + String.format("%.2f", balance));

        // Disable Advance Payment button if invoice exists
        jButton7.setEnabled(selectedInvoiceId <= 0);
    }

    private double initialAdvance = 0.0;

    private void clearInvoiceDetails() {
        DefaultTableModel model = (DefaultTableModel) jTable3.getModel();
        model.setRowCount(0);
        jLabel23.setText("Rs. 0.00"); // Subtotal
        jLabel25.setText("+ 10% (0.00)"); // Additional
        jLabel57.setText("Rs. 0.00"); // Total
        jLabel76.setText("Rs. 0.00"); // Advance
        jLabel62.setText("Rs. 0.00"); // Balance
    }

    public void resetInvoiceUIAndState() {
        // IDs & flags
        selectedInvoiceId = -1;
        selectedCustomerId = -1;
        datesSet = false;
        checkInDate = null;
        checkOutDate = null;
        initialAdvance = 0.0;
        subtotal = 0.0;
        additional = 0.0;
        advance = 0.0;

        // Tables
        ((DefaultTableModel) jTable3.getModel()).setRowCount(0); // cart

        // Labels
        jLabel23.setText("Rs. 0.00");       // Subtotal
        jLabel25.setText("+ 10% (0.00)");   // Additional
        jLabel57.setText("Rs. 0.00");       // Total
        jLabel76.setText("Rs. 0.00");       // Advance (paid so far)
        jLabel62.setText("Rs. 0.00");       // Balance

        // Date pickers
        datePicker3.setDate(null);
        datePicker4.setDate(null);
        datePicker3.setEnabled(true);
        datePicker4.setEnabled(true);
        jButton20.setVisible(true);   // pick dates
        jButton22.setVisible(false);  // clear/change dates (if you use this)

        // Buttons (allow a fresh advance)
        jButton7.setEnabled(true);    // Advance Payment
        jButton5.setEnabled(true);    // Full Payment

        // Any text inputs for amount / remarks
        jFormattedTextField1.setText("0.00");  // payment input

        // Clear other customer fields/labels if you set them
        jLabel79.setText("...");
        jLabel80.setText("...");
    }

    private void updateRoomPriceLabel() {
        String room = (String) jComboBox2.getSelectedItem();
        if (room != null && !room.equals("Select Room Type") && datesSet && checkInDate != null && checkOutDate != null) {
            int typeId = Integer.parseInt(room.split(":")[1]);
            double unitPrice = getRoomPrice(typeId);
            int qty = (Integer) jSpinner1.getValue();
            int nights = getDurationDays();
            double totalRoomPrice = unitPrice * qty * nights;
            jLabel70.setText("Rs. " + String.format("%.2f", totalRoomPrice));
        } else {
            jLabel70.setText("Rs. 0.00");
        }
    }

    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00");

    public void printInvoice(int invoiceId) {
        try {
            // 1) HEADER (single row)
            Map<String, Object> H = fetchHeader(invoiceId);
            if (H.isEmpty()) {
                System.out.println("No invoice found for id: " + invoiceId);
                return;
            }

            // preserve your existing fetchers (queries unchanged)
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

            // Inspect header invoice_total if present (authoritative)
            Double headerInvoiceTotal = (H.get("invoice_total") != null)
                    ? ((Number) H.get("invoice_total")).doubleValue()
                    : null;

            // Decide whether to apply service charge by payment status.
            // Accept values like "Paid", "Full", "Fully Paid"
            String paymentStatus = (String) H.getOrDefault("payment_status", "N/A");
            boolean applyServiceByStatus = false;
            if (paymentStatus != null) {
                String ps = paymentStatus.trim().toUpperCase(Locale.ROOT);
                applyServiceByStatus = ps.contains("PAID") || ps.contains("FULL");
            }

            // computed service charge (if we decide to apply it by rule)
            double computedServiceCharge = applyServiceByStatus ? subTotal * 0.10 : 0.0;

            // if invoice_total exists in DB, derive serviceChargeDisplayed = invoice_total - subtotal
            double serviceChargeDisplayed;
            double invoiceTotal;
            if (headerInvoiceTotal != null) {
                invoiceTotal = headerInvoiceTotal;
                serviceChargeDisplayed = invoiceTotal - subTotal;
                if (serviceChargeDisplayed < 0) {
                    serviceChargeDisplayed = 0.0; // guard
                }
            } else {
                serviceChargeDisplayed = computedServiceCharge;
                invoiceTotal = subTotal + serviceChargeDisplayed;
            }

            // Append service charge as a detail row so it shows in the items list
            boolean appendServiceChargeRow = true;
            if (appendServiceChargeRow && serviceChargeDisplayed > 0.0) {
//                items.add(new InvoiceItemBean("CHARGE", "Service Charge (10%)", "", 1, serviceChargeDisplayed, serviceChargeDisplayed, null));
            }

            double totalPaid = payments.stream()
                    .mapToDouble(p -> ((Number) p.get("amount")).doubleValue())
                    .sum();

            double balanceDue = invoiceTotal - totalPaid;

            String invoiceNo = (String) H.getOrDefault("invoice_no", "N/A");
            String genDate = (String) H.getOrDefault("generated_date", "N/A");

            //Generate Jasper Report
            JasperReport jasperReport = JasperCompileManager.compileReport("src/Reports/hr3.jrxml");

            JRBeanCollectionDataSource dataSource = new JRBeanCollectionDataSource(items);

            Map<String, Object> params = new HashMap<>();
            params.put("invoiceNo", invoiceNo);
            params.put("generatedDate", genDate);
            params.put("paymentStatus", paymentStatus);
//            params.put("customerCode", H.getOrDefault("customer_code", "N/A"));
            params.put("customerName", H.getOrDefault("full_name", "N/A"));
            params.put("nic", H.getOrDefault("nic", "N/A"));
            params.put("phone", H.getOrDefault("phone", "N/A"));
//            params.put("email", H.getOrDefault("email", "N/A"));
//            params.put("address", H.getOrDefault("address", "N/A"));
            params.put("rent_start", H.getOrDefault("rent_start", "N/A"));
            params.put("rent_end", H.getOrDefault("rent_end", "N/A"));
            params.put("duration_days", String.valueOf(H.getOrDefault("duration_days", "N/A")));

            params.put("subTotal", subTotal);
            params.put("serviceCharge", serviceChargeDisplayed);
            params.put("totalAmount", invoiceTotal);
            params.put("totalPaid", totalPaid);
            params.put("balanceDue", balanceDue);

            JasperPrint jasperPrint = JasperFillManager.fillReport(jasperReport, params, dataSource);

            // Show the report
            JasperViewer.viewReport(jasperPrint, false);

            // Choose custom folder (create if missing)
            String saveDir = "C:/Users/User/Downloads/Hotel_Ro_System/invoices/";
            jasperPrint.setProperty("net.sf.jasperreports.export.pdf.force.glyph.rendering", "false");

            JRPdfExporter exporter = new JRPdfExporter();
            exporter.setExporterInput(new SimpleExporterInput(jasperPrint));

// build custom filename and path
            String fileName = invoiceNo + "_" + paymentStatus + ".pdf";
            String filePath = saveDir + fileName; // ← change to your preferred folder

            exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(filePath));

            SimplePdfExporterConfiguration config = new SimplePdfExporterConfiguration();
// config.setForceLineBreakPolicy(false); ← REMOVE THIS LINE
            exporter.setConfiguration(config);

            exporter.exportReport();
            System.out.println("Invoice saved to: " + filePath);

            // Print header (hotel name changed to HotelRo)
            System.out.println("===============================================================");
            System.out.println("                         HotelRo                               ");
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

            // Rent date range: print once (if available) before items
            String rentStart = (String) H.getOrDefault("rent_start", null);
            String rentEnd = (String) H.getOrDefault("rent_end", null);
            Object durObj = H.get("duration_days");
            String duration = (durObj instanceof Number && ((Number) durObj).intValue() > 0)
                    ? ((Number) durObj).intValue() + " Days" : "N/A";

            if (rentStart != null || rentEnd != null) {
                System.out.println("RENT PERIOD");
                System.out.println("--------------------------------------------------------------");
                System.out.println("Rent Period : " + (rentStart != null ? rentStart : "N/A") + " TO " + (rentEnd != null ? rentEnd : "N/A"));
                System.out.println("Duration    : " + duration);
                System.out.println("--------------------------------------------------------------\n");
            }

            // Unified Items
            if (!items.isEmpty()) {
                System.out.println("ITEMS");
                System.out.println("--------------------------------------------------------------");
                System.out.printf("%-8s %-30s %-28s %-6s %-12s%n", "| TYPE", "TITLE", "DESCRIPTION", "QTY", "LINE TOTAL");
                System.out.println("--------------------------------------------------------------");
                for (InvoiceItemBean it : items) {
                    String title = safePad(it.getTitle(), 30);
                    String desc = safePad(it.getDescription(), 28);
                    String qtyStr;
                    if (it.getQty() == (long) it.getQty()) {
                        qtyStr = String.valueOf((long) it.getQty());
                    } else {
                        qtyStr = String.valueOf(it.getQty());
                    }
                    System.out.printf("%-8s %-30s %-28s %-6s %-12s%n",
                            "|" + it.getType(),
                            title,
                            desc,
                            qtyStr,
                            MONEY.format(it.getLineTotal()));
                }
                System.out.println("--------------------------------------------------------------");
                System.out.println("SUBTOTAL:                                     " + MONEY.format(subTotal));
                System.out.println("SERVICE CHARGE:                                " + MONEY.format(serviceChargeDisplayed));
                System.out.println("--------------------------------------------------------------\n");
            } else {
                System.out.println("No items on invoice.\n");
            }

            // Summary
            System.out.println("INVOICE SUMMARY");
            System.out.println("--------------------------------------------------------------");
            System.out.println("Subtotal:                             " + MONEY.format(subTotal));
            System.out.println("Service Charge:                       " + MONEY.format(serviceChargeDisplayed));
            System.out.println("--------------------------------------------------------------");
            System.out.println("TOTAL INVOICE:                        " + MONEY.format(invoiceTotal));
            System.out.println("Total Paid:                           (" + MONEY.format(totalPaid) + ")");
            System.out.println("--------------------------------------------------------------");
            System.out.println("BALANCE DUE:                          " + MONEY.format(balanceDue));
            System.out.println("--------------------------------------------------------------\n");

            // Payments (same)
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

            // Footer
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

        } catch (Exception e) {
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

        // final sort (rooms -> foods -> services -> charge)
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

    // --------------------- DATA FETCHERS (unchanged) ---------------------
    // (fetchHeader, fetchRooms, fetchFoods, fetchService, fetchPayments)
    // paste your existing fetchers here unchanged (you already provided them).
    // Ensure fetchHeader still populates "rent_start" and "rent_end" as strings:
    // H.put("rent_start", rs.getDate("rent_start") != null ? rs.getDate("rent_start").toString() : null);
    // H.put("rent_end", rs.getDate("rent_end") != null ? rs.getDate("rent_end").toString() : null);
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

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {

        try {
            for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (ClassNotFoundException ex) {
            java.util.logging.Logger.getLogger(CashierDashboard.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (InstantiationException ex) {
            java.util.logging.Logger.getLogger(CashierDashboard.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (IllegalAccessException ex) {
            java.util.logging.Logger.getLogger(CashierDashboard.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        } catch (javax.swing.UnsupportedLookAndFeelException ex) {
            java.util.logging.Logger.getLogger(CashierDashboard.class.getName()).log(java.util.logging.Level.SEVERE, null, ex);
        }
        //</editor-fold>
        //</editor-fold>

        /* Create and display the form */
        java.awt.EventQueue.invokeLater(new Runnable() {
            public void run() {
                new CashierDashboard().setVisible(true);
            }
        });
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private com.github.lgooddatepicker.components.DatePicker datePicker3;
    private com.github.lgooddatepicker.components.DatePicker datePicker4;
    private javax.swing.JButton jButton1;
    private javax.swing.JButton jButton10;
    private javax.swing.JButton jButton12;
    private javax.swing.JButton jButton16;
    private javax.swing.JButton jButton17;
    private javax.swing.JButton jButton18;
    private javax.swing.JButton jButton19;
    private javax.swing.JButton jButton2;
    private javax.swing.JButton jButton20;
    private javax.swing.JButton jButton21;
    private javax.swing.JButton jButton22;
    private javax.swing.JButton jButton23;
    private javax.swing.JButton jButton4;
    private javax.swing.JButton jButton5;
    private javax.swing.JButton jButton6;
    private javax.swing.JButton jButton7;
    private javax.swing.JButton jButton8;
    private javax.swing.JButton jButton9;
    private javax.swing.JComboBox<String> jComboBox2;
    private javax.swing.JComboBox<String> jComboBox3;
    private javax.swing.JComboBox<String> jComboBox4;
    private javax.swing.JFormattedTextField jFormattedTextField1;
    private javax.swing.JLabel jLabel1;
    private javax.swing.JLabel jLabel10;
    private javax.swing.JLabel jLabel11;
    private javax.swing.JLabel jLabel12;
    private javax.swing.JLabel jLabel13;
    private javax.swing.JLabel jLabel14;
    private javax.swing.JLabel jLabel15;
    private javax.swing.JLabel jLabel16;
    private javax.swing.JLabel jLabel17;
    private javax.swing.JLabel jLabel18;
    private javax.swing.JLabel jLabel19;
    private javax.swing.JLabel jLabel2;
    private javax.swing.JLabel jLabel20;
    private javax.swing.JLabel jLabel21;
    private javax.swing.JLabel jLabel22;
    private javax.swing.JLabel jLabel23;
    private javax.swing.JLabel jLabel24;
    private javax.swing.JLabel jLabel25;
    private javax.swing.JLabel jLabel26;
    private javax.swing.JLabel jLabel3;
    private javax.swing.JLabel jLabel4;
    private javax.swing.JLabel jLabel43;
    private javax.swing.JLabel jLabel44;
    private javax.swing.JLabel jLabel45;
    private javax.swing.JLabel jLabel46;
    private javax.swing.JLabel jLabel47;
    private javax.swing.JLabel jLabel48;
    private javax.swing.JLabel jLabel49;
    private javax.swing.JLabel jLabel5;
    private javax.swing.JLabel jLabel50;
    private javax.swing.JLabel jLabel51;
    private javax.swing.JLabel jLabel52;
    private javax.swing.JLabel jLabel53;
    private javax.swing.JLabel jLabel54;
    private javax.swing.JLabel jLabel55;
    private javax.swing.JLabel jLabel56;
    private javax.swing.JLabel jLabel57;
    private javax.swing.JLabel jLabel58;
    private javax.swing.JLabel jLabel59;
    private javax.swing.JLabel jLabel6;
    private javax.swing.JLabel jLabel60;
    private javax.swing.JLabel jLabel61;
    private javax.swing.JLabel jLabel62;
    private javax.swing.JLabel jLabel63;
    private javax.swing.JLabel jLabel64;
    private javax.swing.JLabel jLabel65;
    private javax.swing.JLabel jLabel66;
    private javax.swing.JLabel jLabel67;
    private javax.swing.JLabel jLabel68;
    private javax.swing.JLabel jLabel69;
    private javax.swing.JLabel jLabel7;
    private javax.swing.JLabel jLabel70;
    private javax.swing.JLabel jLabel71;
    private javax.swing.JLabel jLabel72;
    private javax.swing.JLabel jLabel73;
    private javax.swing.JLabel jLabel74;
    private javax.swing.JLabel jLabel75;
    private javax.swing.JLabel jLabel76;
    private javax.swing.JLabel jLabel77;
    private javax.swing.JLabel jLabel78;
    private javax.swing.JLabel jLabel79;
    private javax.swing.JLabel jLabel8;
    private javax.swing.JLabel jLabel80;
    private javax.swing.JLabel jLabel81;
    private javax.swing.JLabel jLabel82;
    private javax.swing.JLabel jLabel9;
    private javax.swing.JPanel jPanel1;
    private javax.swing.JPanel jPanel10;
    private javax.swing.JPanel jPanel11;
    private javax.swing.JPanel jPanel12;
    private javax.swing.JPanel jPanel13;
    private javax.swing.JPanel jPanel14;
    private javax.swing.JPanel jPanel15;
    private javax.swing.JPanel jPanel16;
    private javax.swing.JPanel jPanel17;
    private javax.swing.JPanel jPanel18;
    private javax.swing.JPanel jPanel19;
    private javax.swing.JPanel jPanel2;
    private javax.swing.JPanel jPanel20;
    private javax.swing.JPanel jPanel21;
    private javax.swing.JPanel jPanel22;
    private javax.swing.JPanel jPanel23;
    private javax.swing.JPanel jPanel24;
    private javax.swing.JPanel jPanel25;
    private javax.swing.JPanel jPanel26;
    private javax.swing.JPanel jPanel29;
    private javax.swing.JPanel jPanel3;
    private javax.swing.JPanel jPanel30;
    private javax.swing.JPanel jPanel31;
    private javax.swing.JPanel jPanel35;
    private javax.swing.JPanel jPanel36;
    private javax.swing.JPanel jPanel37;
    private javax.swing.JPanel jPanel4;
    private javax.swing.JPanel jPanel40;
    private javax.swing.JPanel jPanel41;
    private javax.swing.JPanel jPanel42;
    private javax.swing.JPanel jPanel43;
    private javax.swing.JPanel jPanel44;
    private javax.swing.JPanel jPanel45;
    private javax.swing.JPanel jPanel46;
    private javax.swing.JPanel jPanel47;
    private javax.swing.JPanel jPanel5;
    private javax.swing.JPanel jPanel50;
    private javax.swing.JPanel jPanel51;
    private javax.swing.JPanel jPanel52;
    private javax.swing.JPanel jPanel6;
    private javax.swing.JPanel jPanel7;
    private javax.swing.JPanel jPanel9;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JScrollPane jScrollPane3;
    private javax.swing.JSpinner jSpinner1;
    private javax.swing.JSpinner jSpinner2;
    private javax.swing.JSpinner jSpinner3;
    private javax.swing.JTabbedPane jTabbedPane1;
    private javax.swing.JTable jTable1;
    private javax.swing.JTable jTable2;
    private javax.swing.JTable jTable3;
    private javax.swing.JTextField jTextField2;
    private javax.swing.JTextField jTextField3;
    private javax.swing.JTextField jTextField5;
    // End of variables declaration//GEN-END:variables
}
