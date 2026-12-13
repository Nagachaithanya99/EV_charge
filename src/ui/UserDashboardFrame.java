package ui;

import dao.BookingDAO;
import dao.PortDAO;
import dao.StationDAO;
import exception.IncompatibleConnectorException;
import exception.InvalidTimeRangeException;
import exception.SlotAlreadyBookedException;
import exception.StationMaintenanceException;
import model.Booking;
import model.ChargingPoint;
import model.ChargingStation;
import model.User;
import util.DistanceUtil;
import util.ReceiptExporter;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SpinnerDateModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;

/** Customer dashboard: find stations, book a port, manage bookings, export receipts. */
public class UserDashboardFrame extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final String[] CONNECTORS = {"TYPE2", "CCS2", "CHADEMO"};

    private final User user;
    private final StationDAO stationDao = new StationDAO();
    private final PortDAO portDao = new PortDAO();
    private final BookingDAO bookingDao = new BookingDAO();

    // Search controls
    private final JComboBox<String> zoneBox = new JComboBox<>();
    private final JComboBox<String> connectorBox = new JComboBox<>();
    private final JComboBox<String> locationBox = new JComboBox<>(DistanceUtil.LANDMARKS.keySet().toArray(new String[0]));

    // Tables & backing lists (row index == list index)
    private final DefaultTableModel stationModel = UiUtil.readOnlyModel("Station", "Zone", "Address", "Distance (km)", "Free Ports");
    private final DefaultTableModel portModel = UiUtil.readOnlyModel("Port", "Charger", "Connector", "Power (kW)", "Rate/kWh", "Status");
    private final DefaultTableModel bookingModel = UiUtil.readOnlyModel("ID", "Station", "Port", "Connector", "Start", "End", "kWh", "Cost", "Status");
    private final JTable stationTable = UiUtil.table(stationModel);
    private final JTable portTable = UiUtil.table(portModel);
    private final JTable bookingTable = UiUtil.table(bookingModel);
    private List<ChargingStation> stations = new ArrayList<>();
    private List<ChargingPoint> ports = new ArrayList<>();
    private List<Booking> myBookings = new ArrayList<>();

    // Booking controls
    private final JSpinner startSpinner = new JSpinner(new SpinnerDateModel(
            new Date(System.currentTimeMillis() + 3_600_000L), null, null, Calendar.MINUTE));
    private final JSpinner durationSpinner = new JSpinner(new SpinnerNumberModel(90, 15, BookingDAO.MAX_DURATION_MINUTES, 15));
    private final JSpinner kwhSpinner = new JSpinner(new SpinnerNumberModel(20.0, 1.0, 150.0, 1.0));
    private final JComboBox<String> vehicleBox = new JComboBox<>(CONNECTORS);
    private final JLabel previewLabel = new JLabel("Select a charging port to preview the cost.");

    public UserDashboardFrame(User user) {
        super("EV Charging - User Dashboard");
        this.user = user;
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1050, 720);
        setLocationRelativeTo(null);

        JLabel welcome = new JLabel("Welcome, " + user.getFullName());
        welcome.setFont(welcome.getFont().deriveFont(Font.BOLD, 15f));
        JButton logout = new JButton("Logout");
        logout.addActionListener(e -> { new LoginFrame().setVisible(true); dispose(); });
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        header.add(welcome, BorderLayout.WEST);
        header.add(logout, BorderLayout.EAST);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Find & Book", buildFindPanel());
        tabs.addTab("My Bookings", buildBookingsPanel());
        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        loadZones();
        searchStations();
        loadMyBookings();
    }

    // ------------------------------------------------------------------ UI building

    private JPanel buildFindPanel() {
        connectorBox.addItem("Any");
        for (String c : CONNECTORS) connectorBox.addItem(c);

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        filters.add(new JLabel("Zone:"));            filters.add(zoneBox);
        filters.add(new JLabel("Connector:"));       filters.add(connectorBox);
        filters.add(new JLabel("My location:"));     filters.add(locationBox);
        JButton search = new JButton("Search Nearest");
        search.addActionListener(e -> searchStations());
        filters.add(search);

        stationTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) loadPorts();
        });
        portTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) updatePreview();
        });

        JPanel stationPanel = titled("Nearest available stations", new JScrollPane(stationTable));
        JPanel portPanel = titled("Charging ports at selected station", new JScrollPane(portTable));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, stationPanel, portPanel);
        split.setResizeWeight(0.5);

        // Booking form
        JSpinner.DateEditor editor = new JSpinner.DateEditor(startSpinner, "yyyy-MM-dd HH:mm");
        startSpinner.setEditor(editor);
        startSpinner.addChangeListener(e -> updatePreview());
        durationSpinner.addChangeListener(e -> updatePreview());
        kwhSpinner.addChangeListener(e -> updatePreview());

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        form.add(new JLabel("Start (yyyy-MM-dd HH:mm):")); form.add(startSpinner);
        form.add(new JLabel("Duration (min):"));            form.add(durationSpinner);
        form.add(new JLabel("Energy (kWh):"));              form.add(kwhSpinner);
        form.add(new JLabel("My vehicle connector:"));      form.add(vehicleBox);
        JButton confirm = new JButton("Confirm Booking");
        confirm.addActionListener(e -> confirmBooking());
        form.add(confirm);

        previewLabel.setBorder(BorderFactory.createEmptyBorder(2, 10, 6, 10));
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(BorderFactory.createTitledBorder("Book selected port"));
        bottom.add(form, BorderLayout.NORTH);
        bottom.add(previewLabel, BorderLayout.CENTER);

        JPanel root = new JPanel(new BorderLayout());
        root.add(filters, BorderLayout.NORTH);
        root.add(split, BorderLayout.CENTER);
        root.add(bottom, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildBookingsPanel() {
        JButton refresh = new JButton("Refresh");
        JButton cancel = new JButton("Cancel Selected");
        JButton export = new JButton("Export Receipt (.txt)");
        refresh.addActionListener(e -> loadMyBookings());
        cancel.addActionListener(e -> cancelSelected());
        export.addActionListener(e -> exportReceipt());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        buttons.add(refresh); buttons.add(cancel); buttons.add(export);

        JPanel root = new JPanel(new BorderLayout());
        root.add(buttons, BorderLayout.NORTH);
        root.add(new JScrollPane(bookingTable), BorderLayout.CENTER);
        return root;
    }

    private JPanel titled(String title, java.awt.Component c) {
        JPanel p = new JPanel(new BorderLayout());
        p.setBorder(BorderFactory.createTitledBorder(title));
        p.add(c, BorderLayout.CENTER);
        return p;
    }

    // ------------------------------------------------------------------ data loading

    private void loadZones() {
        zoneBox.removeAllItems();
        zoneBox.addItem("All Zones");
        try {
            for (String z : stationDao.findZones()) zoneBox.addItem(z);
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
        }
    }

    private void searchStations() {
        String zone = zoneBox.getSelectedIndex() <= 0 ? null : (String) zoneBox.getSelectedItem();
        String connector = connectorBox.getSelectedIndex() <= 0 ? null : (String) connectorBox.getSelectedItem();
        if (connector != null) vehicleBox.setSelectedItem(connector); // sensible default
        double[] loc = DistanceUtil.LANDMARKS.get((String) locationBox.getSelectedItem());
        try {
            stations = stationDao.findNearestAvailable(zone, connector, loc[0], loc[1]);
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
            return;
        }
        stationModel.setRowCount(0);
        for (ChargingStation s : stations) {
            stationModel.addRow(new Object[]{s.getName(), s.getZone(), s.getAddress(),
                    String.format("%.2f", s.getDistanceKm()), s.getAvailablePorts()});
        }
        ports = new ArrayList<>();
        portModel.setRowCount(0);
        updatePreview();
        if (stations.isEmpty()) UiUtil.info(this, "No stations with available ports match your filters.");
        else stationTable.setRowSelectionInterval(0, 0);
    }

    private void loadPorts() {
        int row = stationTable.getSelectedRow();
        portModel.setRowCount(0);
        ports = new ArrayList<>();
        if (row < 0 || row >= stations.size()) { updatePreview(); return; }
        String connector = connectorBox.getSelectedIndex() <= 0 ? null : (String) connectorBox.getSelectedItem();
        try {
            ports = PortDAO.filterByConnector(portDao.findByStation(stations.get(row).getId()), connector);
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
            return;
        }
        for (ChargingPoint p : ports) {
            portModel.addRow(new Object[]{p.getPortCode(), p.getChargerType(), p.getConnectorType(),
                    p.getPowerKw(), UiUtil.money(p.getBaseRatePerKwh()), p.getStatus()});
        }
        updatePreview();
    }

    private void loadMyBookings() {
        try {
            myBookings = bookingDao.findByUser(user.getId());
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
            return;
        }
        bookingModel.setRowCount(0);
        for (Booking b : myBookings) {
            bookingModel.addRow(new Object[]{b.getId(), b.getStationName(), b.getPortCode(), b.getConnectorType(),
                    b.getStartTime().format(UiUtil.DT), b.getEndTime().format(UiUtil.DT),
                    b.getEnergyKwh(), UiUtil.money(b.getTotalCost()), b.getStatus()});
        }
    }

    // ------------------------------------------------------------------ booking

    private LocalDateTime startTime() {
        Date d = (Date) startSpinner.getValue();
        return LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault()).withSecond(0).withNano(0);
    }
    private int durationMinutes() { return ((Number) durationSpinner.getValue()).intValue(); }
    private double kwh() { return ((Number) kwhSpinner.getValue()).doubleValue(); }

    private ChargingPoint selectedPort() {
        int r = portTable.getSelectedRow();
        return (r < 0 || r >= ports.size()) ? null : ports.get(r);
    }

    /** Dynamic tariff preview: peak vs off-peak, GST, and estimated charge time. */
    private void updatePreview() {
        ChargingPoint p = selectedPort();
        if (p == null) {
            previewLabel.setText("Select a charging port to preview the cost.");
            return;
        }
        LocalDateTime start = startTime();
        boolean peak = ChargingPoint.isPeakHour(start);
        double cost = p.calculateChargingCost(kwh(), peak);
        int mins = p.estimateChargeMinutes(kwh());
        String warn = mins > durationMinutes()
                ? " <font color='red'>(window too short - extend duration)</font>" : "";
        previewLabel.setText(String.format(
                "<html>Tariff: <b>%s</b> (%s%.2f/kWh base, %.0f%% GST incl.) &nbsp;|&nbsp; "
                + "Estimated cost: <b>%s</b> &nbsp;|&nbsp; Charge time \u2248 <b>%d min</b>%s &nbsp;|&nbsp; "
                + "Slot: %s \u2192 %s</html>",
                peak ? "PEAK" : "OFF-PEAK", UiUtil.RUPEE, p.getBaseRatePerKwh(), p.getGstRate() * 100,
                UiUtil.money(cost), mins, warn,
                start.format(UiUtil.DT), start.plusMinutes(durationMinutes()).format(UiUtil.DT)));
    }

    private void confirmBooking() {
        ChargingPoint p = selectedPort();
        if (p == null) { UiUtil.warn(this, "Please select a charging port first."); return; }
        if (!p.isBookable()) { UiUtil.error(this, "Port " + p.getPortCode() + " is not available (under maintenance)."); return; }

        LocalDateTime start = startTime();
        LocalDateTime end = start.plusMinutes(durationMinutes());
        String vehicle = (String) vehicleBox.getSelectedItem();
        double cost = p.calculateChargingCost(kwh(), ChargingPoint.isPeakHour(start));
        if (!UiUtil.confirm(this, String.format("Book %s from %s to %s for %.1f kWh?%nEstimated total: %s",
                p.getPortCode(), start.format(UiUtil.DT), end.format(UiUtil.DT), kwh(), UiUtil.money(cost)))) return;

        try {
            Booking b = bookingDao.createBooking(user.getId(), p, vehicle, start, end, kwh());
            UiUtil.info(this, "Booking confirmed!\nBooking ID: " + b.getId() + "\nTotal: " + UiUtil.money(b.getTotalCost()));
            loadMyBookings();
            searchStations();
        } catch (InvalidTimeRangeException ex) {
            UiUtil.error(this, "Invalid time range: " + ex.getMessage());
        } catch (SlotAlreadyBookedException ex) {
            UiUtil.error(this, "Slot unavailable: " + ex.getMessage());
        } catch (StationMaintenanceException ex) {
            UiUtil.error(this, "Maintenance: " + ex.getMessage());
        } catch (IncompatibleConnectorException ex) {
            UiUtil.error(this, "Incompatible connector: " + ex.getMessage());
        } catch (SQLException ex) {
            UiUtil.dbError(this, ex);
        }
    }

    // ------------------------------------------------------------------ my bookings

    private Booking selectedBooking() {
        int r = bookingTable.getSelectedRow();
        if (r < 0 || r >= myBookings.size()) {
            UiUtil.warn(this, "Please select a booking from the table first.");
            return null;
        }
        return myBookings.get(r);
    }

    private void cancelSelected() {
        Booking b = selectedBooking();
        if (b == null) return;
        if (!Booking.CONFIRMED.equals(b.getStatus())) {
            UiUtil.error(this, "Only CONFIRMED bookings can be cancelled (this one is " + b.getStatus() + ").");
            return;
        }
        if (!UiUtil.confirm(this, "Cancel booking #" + b.getId() + "?")) return;
        try {
            if (bookingDao.cancelBooking(b.getId(), user.getId())) {
                UiUtil.info(this, "Booking #" + b.getId() + " cancelled.");
            } else {
                UiUtil.error(this, "This booking can no longer be cancelled (it may have already started).");
            }
            loadMyBookings();
        } catch (SQLException ex) {
            UiUtil.dbError(this, ex);
        }
    }

    private void exportReceipt() {
        Booking b = selectedBooking();
        if (b == null) return;
        if (Booking.CANCELLED.equals(b.getStatus())) {
            UiUtil.error(this, "Receipts are not available for cancelled bookings.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("receipt_booking_" + b.getId() + ".txt"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        File f = chooser.getSelectedFile();
        if (!f.getName().toLowerCase().endsWith(".txt")) f = new File(f.getParentFile(), f.getName() + ".txt");
        try {
            ReceiptExporter.export(b, f);
            UiUtil.info(this, "Receipt saved to:\n" + f.getAbsolutePath());
        } catch (IOException ex) {
            UiUtil.error(this, "Could not write receipt: " + ex.getMessage());
        }
    }
}
