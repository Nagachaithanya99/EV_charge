package ui;

import dao.BookingDAO;
import dao.PortDAO;
import dao.StationDAO;
import model.Booking;
import model.ChargingPoint;
import model.ChargingStation;
import model.User;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Admin dashboard: manage stations/ports, toggle maintenance, view bookings & revenue. */
public class AdminDashboardFrame extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final String[] CONNECTORS = {"TYPE2", "CCS2", "CHADEMO"};

    private final StationDAO stationDao = new StationDAO();
    private final PortDAO portDao = new PortDAO();
    private final BookingDAO bookingDao = new BookingDAO();

    private final DefaultTableModel stationModel = UiUtil.readOnlyModel("ID", "Name", "Zone", "Address", "Latitude", "Longitude", "Status");
    private final DefaultTableModel portModel = UiUtil.readOnlyModel("ID", "Port", "Charger", "Connector", "Power (kW)", "Rate/kWh", "Status");
    private final DefaultTableModel bookingModel = UiUtil.readOnlyModel("ID", "Customer", "Station", "Port", "Start", "End", "kWh", "Cost", "Status");
    private final JTable stationTable = UiUtil.table(stationModel);
    private final JTable portTable = UiUtil.table(portModel);
    private final JTable bookingTable = UiUtil.table(bookingModel);
    private List<ChargingStation> stations = new ArrayList<>();
    private List<ChargingPoint> ports = new ArrayList<>();

    private final JLabel revenueLabel = new JLabel(" ");
    private final JTextArea revenueArea = new JTextArea(6, 40);

    public AdminDashboardFrame(User admin) {
        super("EV Charging - Admin Dashboard");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1100, 720);
        setLocationRelativeTo(null);

        JLabel welcome = new JLabel("Admin: " + admin.getFullName());
        welcome.setFont(welcome.getFont().deriveFont(Font.BOLD, 15f));
        JButton logout = new JButton("Logout");
        logout.addActionListener(e -> { new LoginFrame().setVisible(true); dispose(); });
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        header.add(welcome, BorderLayout.WEST);
        header.add(logout, BorderLayout.EAST);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Stations & Ports", buildManagePanel());
        tabs.addTab("Bookings & Revenue", buildBookingsPanel());
        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        loadStations();
        loadBookings();
    }

    // ------------------------------------------------------------------ UI building

    private JPanel buildManagePanel() {
        JButton addS = new JButton("Add Station");
        JButton editS = new JButton("Edit Station");
        JButton delS = new JButton("Delete Station");
        JButton refS = new JButton("Refresh");
        addS.addActionListener(e -> addStation());
        editS.addActionListener(e -> editStation());
        delS.addActionListener(e -> deleteStation());
        refS.addActionListener(e -> loadStations());
        JPanel sBtns = new JPanel(new FlowLayout(FlowLayout.LEFT));
        sBtns.add(addS); sBtns.add(editS); sBtns.add(delS); sBtns.add(refS);

        JPanel sPanel = new JPanel(new BorderLayout());
        sPanel.setBorder(BorderFactory.createTitledBorder("Stations"));
        sPanel.add(sBtns, BorderLayout.NORTH);
        sPanel.add(new JScrollPane(stationTable), BorderLayout.CENTER);

        JButton addP = new JButton("Add Port");
        JButton editP = new JButton("Edit Port");
        JButton delP = new JButton("Delete Port");
        JButton toggleP = new JButton("Toggle AVAILABLE / MAINTENANCE");
        addP.addActionListener(e -> addPort());
        editP.addActionListener(e -> editPort());
        delP.addActionListener(e -> deletePort());
        toggleP.addActionListener(e -> togglePort());
        JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.LEFT));
        pBtns.add(addP); pBtns.add(editP); pBtns.add(delP); pBtns.add(toggleP);

        JPanel pPanel = new JPanel(new BorderLayout());
        pPanel.setBorder(BorderFactory.createTitledBorder("Ports of selected station"));
        pPanel.add(pBtns, BorderLayout.NORTH);
        pPanel.add(new JScrollPane(portTable), BorderLayout.CENTER);

        stationTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) loadPorts();
        });

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, sPanel, pPanel);
        split.setResizeWeight(0.5);
        JPanel root = new JPanel(new BorderLayout());
        root.add(split, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildBookingsPanel() {
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> loadBookings());
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(refresh);
        revenueLabel.setFont(revenueLabel.getFont().deriveFont(Font.BOLD, 14f));
        top.add(revenueLabel);

        revenueArea.setEditable(false);
        revenueArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JScrollPane summary = new JScrollPane(revenueArea);
        summary.setBorder(BorderFactory.createTitledBorder("Revenue by station (excludes cancelled)"));

        JPanel root = new JPanel(new BorderLayout());
        root.add(top, BorderLayout.NORTH);
        root.add(new JScrollPane(bookingTable), BorderLayout.CENTER);
        root.add(summary, BorderLayout.SOUTH);
        return root;
    }

    // ------------------------------------------------------------------ loading

    private void loadStations() {
        int keep = stationTable.getSelectedRow();
        try {
            stations = stationDao.findAll();
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
            return;
        }
        stationModel.setRowCount(0);
        for (ChargingStation s : stations) {
            stationModel.addRow(new Object[]{s.getId(), s.getName(), s.getZone(), s.getAddress(),
                    s.getLatitude(), s.getLongitude(), s.getStatus()});
        }
        if (!stations.isEmpty()) {
            int sel = (keep >= 0 && keep < stations.size()) ? keep : 0;
            stationTable.setRowSelectionInterval(sel, sel);
        } else {
            loadPorts();
        }
    }

    private void loadPorts() {
        ports = new ArrayList<>();
        portModel.setRowCount(0);
        ChargingStation s = selectedStation(false);
        if (s == null) return;
        try {
            ports = portDao.findByStation(s.getId());
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
            return;
        }
        for (ChargingPoint p : ports) {
            portModel.addRow(new Object[]{p.getId(), p.getPortCode(), p.getChargerType(), p.getConnectorType(),
                    p.getPowerKw(), UiUtil.money(p.getBaseRatePerKwh()), p.getStatus()});
        }
    }

    private void loadBookings() {
        List<Booking> all;
        try {
            all = bookingDao.findAll();
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
            return;
        }
        bookingModel.setRowCount(0);
        for (Booking b : all) {
            bookingModel.addRow(new Object[]{b.getId(), b.getUserName(), b.getStationName(), b.getPortCode(),
                    b.getStartTime().format(UiUtil.DT), b.getEndTime().format(UiUtil.DT),
                    b.getEnergyKwh(), UiUtil.money(b.getTotalCost()), b.getStatus()});
        }
        long active = all.stream().filter(b -> !Booking.CANCELLED.equals(b.getStatus())).count();
        revenueLabel.setText(String.format("   Total revenue: %s   |   Bookings: %d (%d non-cancelled)",
                UiUtil.money(BookingDAO.totalRevenue(all)), all.size(), active));

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Double> e : BookingDAO.revenueByStation(all).entrySet()) {
            sb.append(String.format("%-35s %12s%n", e.getKey(), UiUtil.money(e.getValue())));
        }
        revenueArea.setText(sb.length() == 0 ? "No revenue yet." : sb.toString());
    }

    private ChargingStation selectedStation(boolean warn) {
        int r = stationTable.getSelectedRow();
        if (r < 0 || r >= stations.size()) {
            if (warn) UiUtil.warn(this, "Please select a station first.");
            return null;
        }
        return stations.get(r);
    }

    private ChargingPoint selectedPort() {
        int r = portTable.getSelectedRow();
        if (r < 0 || r >= ports.size()) {
            UiUtil.warn(this, "Please select a port first.");
            return null;
        }
        return ports.get(r);
    }

    // ------------------------------------------------------------------ station actions

    private void addStation() {
        ChargingStation s = promptStation(null);
        if (s == null) return;
        try {
            stationDao.insert(s);
            loadStations();
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
        }
    }

    private void editStation() {
        ChargingStation existing = selectedStation(true);
        if (existing == null) return;
        ChargingStation s = promptStation(existing);
        if (s == null) return;
        try {
            stationDao.update(s);
            loadStations();
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
        }
    }

    private void deleteStation() {
        ChargingStation s = selectedStation(true);
        if (s == null) return;
        if (!UiUtil.confirm(this, "Delete station '" + s.getName() + "' and all of its ports?")) return;
        try {
            stationDao.delete(s.getId());
            loadStations();
        } catch (SQLIntegrityConstraintViolationException e) {
            UiUtil.error(this, "Cannot delete '" + s.getName() + "' because its ports have booking history.\n"
                    + "Set the station status to MAINTENANCE instead.");
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
        }
    }

    /** Shows the add/edit dialog; loops until input is valid or the user cancels. Returns null on cancel. */
    private ChargingStation promptStation(ChargingStation ex) {
        JTextField name = new JTextField(ex == null ? "" : ex.getName(), 20);
        JTextField address = new JTextField(ex == null ? "" : ex.getAddress());
        JTextField zone = new JTextField(ex == null ? "" : ex.getZone());
        JTextField lat = new JTextField(ex == null ? "12.9716" : String.valueOf(ex.getLatitude()));
        JTextField lon = new JTextField(ex == null ? "77.5946" : String.valueOf(ex.getLongitude()));
        JComboBox<String> status = new JComboBox<>(new String[]{"ACTIVE", "MAINTENANCE"});
        if (ex != null) status.setSelectedItem(ex.getStatus());

        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        p.add(new JLabel("Name:")); p.add(name);
        p.add(new JLabel("Address:")); p.add(address);
        p.add(new JLabel("Zone (e.g. East):")); p.add(zone);
        p.add(new JLabel("Latitude:")); p.add(lat);
        p.add(new JLabel("Longitude:")); p.add(lon);
        p.add(new JLabel("Status:")); p.add(status);

        while (true) {
            int r = JOptionPane.showConfirmDialog(this, p, ex == null ? "Add Station" : "Edit Station",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return null;
            try {
                String n = name.getText().trim(), a = address.getText().trim(), z = zone.getText().trim();
                if (n.isEmpty() || a.isEmpty() || z.isEmpty()) {
                    throw new IllegalArgumentException("Name, address and zone are required.");
                }
                double la = Double.parseDouble(lat.getText().trim());
                double lo = Double.parseDouble(lon.getText().trim());
                if (la < -90 || la > 90 || lo < -180 || lo > 180) {
                    throw new IllegalArgumentException("Latitude must be -90..90 and longitude -180..180.");
                }
                return new ChargingStation(ex == null ? 0 : ex.getId(), n, a, z, la, lo, (String) status.getSelectedItem());
            } catch (NumberFormatException nfe) {
                UiUtil.error(this, "Latitude and longitude must be valid numbers.");
            } catch (IllegalArgumentException iae) {
                UiUtil.error(this, iae.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ port actions

    private void addPort() {
        ChargingStation s = selectedStation(true);
        if (s == null) return;
        ChargingPoint p = promptPort(null, s.getId());
        if (p == null) return;
        try {
            portDao.insert(p);
            loadPorts();
        } catch (SQLIntegrityConstraintViolationException e) {
            UiUtil.error(this, "Port code '" + p.getPortCode() + "' already exists at this station.");
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
        }
    }

    private void editPort() {
        ChargingPoint existing = selectedPort();
        if (existing == null) return;
        ChargingPoint p = promptPort(existing, existing.getStationId());
        if (p == null) return;
        try {
            portDao.update(p);
            loadPorts();
        } catch (SQLIntegrityConstraintViolationException e) {
            UiUtil.error(this, "Port code '" + p.getPortCode() + "' already exists at this station.");
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
        }
    }

    private void deletePort() {
        ChargingPoint p = selectedPort();
        if (p == null) return;
        if (!UiUtil.confirm(this, "Delete port " + p.getPortCode() + "?")) return;
        try {
            portDao.delete(p.getId());
            loadPorts();
        } catch (SQLIntegrityConstraintViolationException e) {
            UiUtil.error(this, "Cannot delete port " + p.getPortCode() + " because it has booking history.\n"
                    + "Set its status to MAINTENANCE instead.");
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
        }
    }

    private void togglePort() {
        ChargingPoint p = selectedPort();
        if (p == null) return;
        String next = p.isBookable() ? ChargingPoint.STATUS_MAINTENANCE : ChargingPoint.STATUS_AVAILABLE;
        try {
            portDao.updateStatus(p.getId(), next);
            loadPorts();
        } catch (SQLException e) {
            UiUtil.dbError(this, e);
        }
    }

    private ChargingPoint promptPort(ChargingPoint ex, int stationId) {
        JTextField code = new JTextField(ex == null ? "" : ex.getPortCode(), 12);
        JComboBox<String> type = new JComboBox<>(new String[]{"AC", "DC"});
        JComboBox<String> connector = new JComboBox<>(CONNECTORS);
        JTextField power = new JTextField(ex == null ? "7.4" : String.valueOf(ex.getPowerKw()));
        JTextField rate = new JTextField(ex == null ? "12.0" : String.valueOf(ex.getBaseRatePerKwh()));
        JComboBox<String> status = new JComboBox<>(new String[]{"AVAILABLE", "MAINTENANCE"});
        if (ex != null) {
            type.setSelectedItem(ex.getChargerType());
            connector.setSelectedItem(ex.getConnectorType());
            status.setSelectedItem(ex.getStatus());
        }
        JPanel p = new JPanel(new GridLayout(0, 2, 6, 6));
        p.add(new JLabel("Port code (e.g. A1):")); p.add(code);
        p.add(new JLabel("Charger type:")); p.add(type);
        p.add(new JLabel("Connector:")); p.add(connector);
        p.add(new JLabel("Power (kW):")); p.add(power);
        p.add(new JLabel("Base rate (INR/kWh):")); p.add(rate);
        p.add(new JLabel("Status:")); p.add(status);

        while (true) {
            int r = JOptionPane.showConfirmDialog(this, p, ex == null ? "Add Port" : "Edit Port",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (r != JOptionPane.OK_OPTION) return null;
            try {
                String c = code.getText().trim();
                if (c.isEmpty()) throw new IllegalArgumentException("Port code is required.");
                double kw = Double.parseDouble(power.getText().trim());
                double rt = Double.parseDouble(rate.getText().trim());
                if (kw <= 0 || rt <= 0) throw new IllegalArgumentException("Power and rate must be greater than zero.");
                String t = (String) type.getSelectedItem();
                String conn = (String) connector.getSelectedItem();
                if ("AC".equals(t) && !"TYPE2".equals(conn)) {
                    throw new IllegalArgumentException("AC chargers use the TYPE2 connector.");
                }
                if ("DC".equals(t) && "TYPE2".equals(conn)) {
                    throw new IllegalArgumentException("DC fast chargers use CCS2 or CHADEMO connectors.");
                }
                return ChargingPoint.create(t, ex == null ? 0 : ex.getId(), stationId, c, conn, kw, rt,
                        (String) status.getSelectedItem());
            } catch (NumberFormatException nfe) {
                UiUtil.error(this, "Power and rate must be valid numbers.");
            } catch (IllegalArgumentException iae) {
                UiUtil.error(this, iae.getMessage());
            }
        }
    }
}
