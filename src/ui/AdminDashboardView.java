package ui;

import dao.BookingDAO;
import dao.PortDAO;
import dao.StationDAO;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import model.ACStandardCharger;
import model.Booking;
import model.ChargingPoint;
import model.ChargingStation;
import model.DCFastCharger;
import model.User;

import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Admin dashboard: manage stations/ports, toggle maintenance, view bookings & revenue. */
public class AdminDashboardView {

    private static final String[] CONNECTORS = {"TYPE2", "CCS2", "CHADEMO"};

    private final StationDAO stationDao = new StationDAO();
    private final PortDAO portDao = new PortDAO();
    private final BookingDAO bookingDao = new BookingDAO();
    private final BorderPane root = new BorderPane();

    private final ObservableList<ChargingStation> stationItems = FXCollections.observableArrayList();
    private final ObservableList<ChargingPoint> portItems = FXCollections.observableArrayList();
    private final ObservableList<Booking> bookingItems = FXCollections.observableArrayList();
    private final TableView<ChargingStation> stationTable = Fx.table("No stations yet - click 'Add Station'.");
    private final TableView<ChargingPoint> portTable = Fx.table("This station has no ports yet - click 'Add Port'.");
    private final TableView<Booking> bookingTable = Fx.table("No bookings yet.");

    private final Fx.StatCard stationsCard = new Fx.StatCard("STATIONS");
    private final Fx.StatCard revenueCard = new Fx.StatCard("TOTAL REVENUE");
    private final Fx.StatCard bookingsCard = new Fx.StatCard("BOOKINGS (ALL)");
    private final Fx.StatCard sessionsCard = new Fx.StatCard("SESSIONS THIS RUN (AC / DC)");
    private final Label healthSummary = new Label("Loading station status…");

    private final CategoryAxis xAxis = new CategoryAxis();
    private final NumberAxis yAxis = new NumberAxis();
    private final BarChart<String, Number> chart = new BarChart<>(xAxis, yAxis);

    public AdminDashboardView(User admin) {
        Label title = new Label("\u26A1 EV Charging  \u2022  Admin");
        title.getStyleClass().add("header-title");
        Label sub = new Label("Signed in as " + admin.getFullName());
        sub.getStyleClass().add("header-sub");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button logout = new Button("Logout");
        logout.getStyleClass().add("logout-button");
        logout.setOnAction(e -> App.showLogin());
        Button theme = new Button("◐ Theme");
        theme.getStyleClass().add("logout-button");
        theme.setOnAction(e -> App.toggleTheme());
        HBox bar = new HBox(12, new VBox(2, title, sub), spacer, theme, logout);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("header-bar");
        Fx.animateEntrance(bar, 0);
        root.setTop(bar);

        TabPane tabs = new TabPane(new Tab("Stations & Ports", buildManagePane()),
                new Tab("Bookings & Revenue", buildRevenuePane()));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("content-tabs");
        root.setLeft(buildSidebar(tabs, admin));
        root.setCenter(tabs);
        root.getStyleClass().addAll("dashboard-root", "admin-dashboard");

        buildTables();
        loadStations();
        loadBookings();
    }

    public BorderPane getRoot() { return root; }

    private VBox buildSidebar(TabPane tabs, User admin) {
        Label brand = new Label("VOLT\nCONTROL");
        brand.getStyleClass().add("sidebar-brand");
        Label caption = new Label("OPERATIONS");
        caption.getStyleClass().add("sidebar-caption");
        Button network = navButton("▦   Stations & ports", 0, tabs);
        Button revenue = navButton("◈   Revenue & trips", 1, tabs);
        VBox links = new VBox(8, network, revenue);
        Label who = new Label(admin.getFullName());
        who.getStyleClass().add("sidebar-user");
        Label role = new Label("SYSTEM ADMIN");
        role.getStyleClass().add("sidebar-caption");
        VBox profile = new VBox(4, who, role);
        profile.getStyleClass().add("sidebar-profile");
        Region fill = new Region();
        VBox.setVgrow(fill, Priority.ALWAYS);
        VBox sidebar = new VBox(24, brand, caption, links, fill, profile);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(220);
        sidebar.setMinWidth(190);
        return sidebar;
    }

    private Button navButton(String title, int index, TabPane tabs) {
        Button button = new Button(title);
        button.getStyleClass().add("sidebar-nav");
        if (index == 0) button.getStyleClass().add("active");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(e -> tabs.getSelectionModel().select(index));
        tabs.getSelectionModel().selectedIndexProperty().addListener((o, oldIndex, newIndex) -> {
            button.getStyleClass().remove("active");
            if (newIndex.intValue() == index) button.getStyleClass().add("active");
        });
        return button;
    }

    // ------------------------------------------------------------------ layout

    private Button btn(String text, String style, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add(style);
        b.setOnAction(e -> action.run());
        return b;
    }

    private VBox section(String title, HBox buttons, TableView<?> table) {
        Label l = new Label(title);
        l.getStyleClass().add("section-title");
        VBox box = new VBox(8, l, buttons, table);
        box.getStyleClass().add("card");
        Fx.addHoverMotion(box);
        VBox.setVgrow(table, Priority.ALWAYS);
        return box;
    }

    private VBox buildManagePane() {
        HBox sBtns = new HBox(8,
                btn("Add Station", "primary-button", this::addStation),
                btn("Edit Station", "secondary-button", this::editStation),
                btn("Delete Station", "danger-button", this::deleteStation),
                btn("Refresh", "secondary-button", this::loadStations));
        HBox pBtns = new HBox(8,
                btn("Add Port", "primary-button", this::addPort),
                btn("Edit Port", "secondary-button", this::editPort),
                btn("Delete Port", "danger-button", this::deletePort),
                btn("Toggle AVAILABLE / MAINTENANCE", "secondary-button", this::togglePort));

        SplitPane split = new SplitPane(section("Stations", sBtns, stationTable),
                section("Ports of the selected station", pBtns, portTable));
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.5);
        Label healthTitle = new Label("Network health");
        healthTitle.getStyleClass().add("section-title");
        Label healthHint = new Label("Live station status and charging port controls");
        healthHint.getStyleClass().add("muted");
        healthSummary.getStyleClass().add("health-summary");
        VBox health = new VBox(5, healthTitle, healthHint, stationsCard, healthSummary);
        health.getStyleClass().add("health-banner");
        VBox pane = new VBox(12, health, split);
        VBox.setVgrow(split, Priority.ALWAYS);
        pane.setPadding(new Insets(14));
        Fx.animateEntrance(split, 80);
        return pane;
    }

    private VBox buildRevenuePane() {
        yAxis.setLabel("Revenue (" + Fx.RUPEE + ")");
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setTitle("Revenue by station");
        chart.setPrefWidth(430);
        chart.setMinWidth(330);

        HBox stats = new HBox(14, revenueCard, bookingsCard, sessionsCard);
        HBox btns = new HBox(8, btn("Refresh", "secondary-button", this::loadBookings));
        VBox tableBox = section("Recent activity · all bookings", btns, bookingTable);
        VBox chartBox = new VBox(chart);
        chartBox.getStyleClass().add("card");
        Fx.addHoverMotion(chartBox);
        HBox center = new HBox(14, tableBox, chartBox);
        HBox.setHgrow(tableBox, Priority.ALWAYS);
        VBox.setVgrow(center, Priority.ALWAYS);

        VBox pane = new VBox(12, stats, center);
        pane.setPadding(new Insets(14));
        Fx.animateEntrance(stats, 50);
        Fx.animateEntrance(center, 110);
        return pane;
    }

    private void buildTables() {
        stationTable.setItems(stationItems);
        stationTable.getColumns().add(Fx.col("ID", (ChargingStation s) -> String.valueOf(s.getId())));
        stationTable.getColumns().add(Fx.col("Name", (ChargingStation s) -> s.getName()));
        stationTable.getColumns().add(Fx.col("Zone", (ChargingStation s) -> s.getZone()));
        stationTable.getColumns().add(Fx.col("Address", (ChargingStation s) -> s.getAddress()));
        stationTable.getColumns().add(Fx.col("Latitude", (ChargingStation s) -> String.valueOf(s.getLatitude())));
        stationTable.getColumns().add(Fx.col("Longitude", (ChargingStation s) -> String.valueOf(s.getLongitude())));
        stationTable.getColumns().add(Fx.statusCol("Status", (ChargingStation s) -> s.getStatus()));
        stationTable.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> loadPorts());

        portTable.setItems(portItems);
        portTable.getColumns().add(Fx.col("ID", (ChargingPoint p) -> String.valueOf(p.getId())));
        portTable.getColumns().add(Fx.col("Port", (ChargingPoint p) -> p.getPortCode()));
        portTable.getColumns().add(Fx.col("Charger", (ChargingPoint p) -> p.getChargerType()));
        portTable.getColumns().add(Fx.col("Connector", (ChargingPoint p) -> p.getConnectorType()));
        portTable.getColumns().add(Fx.col("Power (kW)", (ChargingPoint p) -> String.valueOf(p.getPowerKw())));
        portTable.getColumns().add(Fx.col("Rate / kWh", (ChargingPoint p) -> Fx.money(p.getBaseRatePerKwh())));
        portTable.getColumns().add(Fx.statusCol("Status", (ChargingPoint p) -> p.getStatus()));

        bookingTable.setItems(bookingItems);
        bookingTable.getColumns().add(Fx.col("ID", (Booking b) -> String.valueOf(b.getId())));
        bookingTable.getColumns().add(Fx.col("Customer", (Booking b) -> b.getUserName()));
        bookingTable.getColumns().add(Fx.col("Station", (Booking b) -> b.getStationName()));
        bookingTable.getColumns().add(Fx.col("Port", (Booking b) -> b.getPortCode()));
        bookingTable.getColumns().add(Fx.col("Start", (Booking b) -> b.getStartTime().format(Fx.DT)));
        bookingTable.getColumns().add(Fx.col("End", (Booking b) -> b.getEndTime().format(Fx.DT)));
        bookingTable.getColumns().add(Fx.col("kWh", (Booking b) -> String.valueOf(b.getEnergyKwh())));
        bookingTable.getColumns().add(Fx.col("Cost", (Booking b) -> Fx.money(b.getTotalCost())));
        bookingTable.getColumns().add(Fx.statusCol("Status", (Booking b) -> b.getStatus()));
    }

    // ------------------------------------------------------------------ loading

    private void loadStations() {
        ChargingStation keep = stationTable.getSelectionModel().getSelectedItem();
        Async.run(stationDao::findAll, list -> {
            stationItems.setAll(list);
            stationsCard.set(String.valueOf(list.size()));
            long activeCount = list.stream().filter(s -> "ACTIVE".equalsIgnoreCase(s.getStatus())).count();
            healthSummary.setText(activeCount + " active  ·  " + (list.size() - activeCount) + " in maintenance");
            if (list.isEmpty()) { portItems.clear(); return; }
            int idx = 0;
            if (keep != null) {
                for (int i = 0; i < list.size(); i++) if (list.get(i).getId() == keep.getId()) idx = i;
            }
            stationTable.getSelectionModel().select(idx);
        });
    }

    private void loadPorts() {
        ChargingStation s = stationTable.getSelectionModel().getSelectedItem();
        if (s == null) { portItems.clear(); return; }
        Async.run(() -> portDao.findByStation(s.getId()), portItems::setAll);
    }

    private void loadBookings() {
        Async.run(bookingDao::findAll, all -> {
            bookingItems.setAll(all);
            long active = all.stream().filter(b -> !Booking.CANCELLED.equals(b.getStatus())).count();
            revenueCard.set(Fx.money(BookingDAO.totalRevenue(all)));
            bookingsCard.set(all.size() + " (" + active + " active)");
            sessionsCard.set(ACStandardCharger.getSessionCount() + " / " + DCFastCharger.getSessionCount());

            XYChart.Series<String, Number> series = new XYChart.Series<>();
            for (Map.Entry<String, Double> e : BookingDAO.revenueByStation(all).entrySet()) {
                series.getData().add(new XYChart.Data<>(e.getKey(), e.getValue()));
            }
            chart.getData().clear();
            chart.getData().add(series);
        });
    }

    // ------------------------------------------------------------------ selection helpers

    private ChargingStation selectedStation() {
        ChargingStation s = stationTable.getSelectionModel().getSelectedItem();
        if (s == null) Fx.warn("Please select a station first.");
        return s;
    }

    private ChargingPoint selectedPort() {
        ChargingPoint p = portTable.getSelectionModel().getSelectedItem();
        if (p == null) Fx.warn("Please select a port first.");
        return p;
    }

    // ------------------------------------------------------------------ station actions

    private void addStation() {
        promptStation(null).ifPresent(s -> Async.run(() -> stationDao.insert(s), id -> loadStations()));
    }

    private void editStation() {
        ChargingStation existing = selectedStation();
        if (existing == null) return;
        promptStation(existing).ifPresent(s -> Async.run(() -> { stationDao.update(s); return Boolean.TRUE; },
                ok -> loadStations()));
    }

    private void deleteStation() {
        ChargingStation s = selectedStation();
        if (s == null) return;
        if (!Fx.confirm("Delete station '" + s.getName() + "' and all of its ports?")) return;
        Async.run(() -> { stationDao.delete(s.getId()); return Boolean.TRUE; },
                ok -> loadStations(),
                err -> {
                    if (err instanceof SQLIntegrityConstraintViolationException) {
                        Fx.error("Cannot delete '" + s.getName() + "' because its ports have booking history.\n"
                                + "Set the station status to MAINTENANCE instead.");
                    } else Fx.showThrowable(err);
                });
    }

    /** Add/edit dialog with inline validation (OK stays disabled-in-effect until input is valid). */
    private Optional<ChargingStation> promptStation(ChargingStation ex) {
        Dialog<ChargingStation> d = new Dialog<>();
        d.setTitle(ex == null ? "Add Station" : "Edit Station");
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        App.style(d.getDialogPane());

        TextField name = new TextField(ex == null ? "" : ex.getName());
        TextField address = new TextField(ex == null ? "" : ex.getAddress());
        TextField zone = new TextField(ex == null ? "" : ex.getZone());
        TextField lat = new TextField(ex == null ? "12.9716" : String.valueOf(ex.getLatitude()));
        TextField lon = new TextField(ex == null ? "77.5946" : String.valueOf(ex.getLongitude()));
        ComboBox<String> status = new ComboBox<>();
        status.getItems().addAll("ACTIVE", "MAINTENANCE");
        status.setValue(ex == null ? "ACTIVE" : ex.getStatus());

        GridPane g = new GridPane();
        g.setHgap(10); g.setVgap(10); g.setPadding(new Insets(10));
        g.addRow(0, new Label("Name"), name);
        g.addRow(1, new Label("Address"), address);
        g.addRow(2, new Label("Zone (e.g. East)"), zone);
        g.addRow(3, new Label("Latitude"), lat);
        g.addRow(4, new Label("Longitude"), lon);
        g.addRow(5, new Label("Status"), status);
        Label err = new Label();
        err.getStyleClass().add("error-text");
        d.getDialogPane().setContent(new VBox(8, g, err));

        final ChargingStation[] holder = new ChargingStation[1];
        ((Button) d.getDialogPane().lookupButton(ButtonType.OK)).addEventFilter(ActionEvent.ACTION, ev -> {
            try {
                String n = name.getText().trim(), a = address.getText().trim(), z = zone.getText().trim();
                if (n.isEmpty() || a.isEmpty() || z.isEmpty()) throw new IllegalArgumentException("Name, address and zone are required.");
                double la = Double.parseDouble(lat.getText().trim());
                double lo = Double.parseDouble(lon.getText().trim());
                if (la < -90 || la > 90 || lo < -180 || lo > 180) {
                    throw new IllegalArgumentException("Latitude must be -90..90 and longitude -180..180.");
                }
                holder[0] = new ChargingStation(ex == null ? 0 : ex.getId(), n, a, z, la, lo, status.getValue());
            } catch (NumberFormatException nfe) {
                err.setText("Latitude and longitude must be valid numbers.");
                ev.consume();
            } catch (IllegalArgumentException iae) {
                err.setText(iae.getMessage());
                ev.consume();
            }
        });
        d.setResultConverter(bt -> bt == ButtonType.OK ? holder[0] : null);
        return d.showAndWait();
    }

    // ------------------------------------------------------------------ port actions

    private void addPort() {
        ChargingStation s = selectedStation();
        if (s == null) return;
        promptPort(null, s.getId()).ifPresent(p -> Async.run(() -> { portDao.insert(p); return Boolean.TRUE; },
                ok -> loadPorts(), err -> portError(err, p)));
    }

    private void editPort() {
        ChargingPoint existing = selectedPort();
        if (existing == null) return;
        promptPort(existing, existing.getStationId()).ifPresent(p -> Async.run(() -> { portDao.update(p); return Boolean.TRUE; },
                ok -> loadPorts(), err -> portError(err, p)));
    }

    private void portError(Throwable err, ChargingPoint p) {
        if (err instanceof SQLIntegrityConstraintViolationException) {
            Fx.error("Port code '" + p.getPortCode() + "' already exists at this station.");
        } else Fx.showThrowable(err);
    }

    private void deletePort() {
        ChargingPoint p = selectedPort();
        if (p == null) return;
        if (!Fx.confirm("Delete port " + p.getPortCode() + "?")) return;
        Async.run(() -> { portDao.delete(p.getId()); return Boolean.TRUE; },
                ok -> loadPorts(),
                err -> {
                    if (err instanceof SQLIntegrityConstraintViolationException) {
                        Fx.error("Cannot delete port " + p.getPortCode() + " because it has booking history.\n"
                                + "Set its status to MAINTENANCE instead.");
                    } else Fx.showThrowable(err);
                });
    }

    private void togglePort() {
        ChargingPoint p = selectedPort();
        if (p == null) return;
        String next = p.isBookable() ? ChargingPoint.STATUS_MAINTENANCE : ChargingPoint.STATUS_AVAILABLE;
        Async.run(() -> { portDao.updateStatus(p.getId(), next); return Boolean.TRUE; }, ok -> loadPorts());
    }

    private Optional<ChargingPoint> promptPort(ChargingPoint ex, int stationId) {
        Dialog<ChargingPoint> d = new Dialog<>();
        d.setTitle(ex == null ? "Add Port" : "Edit Port");
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        App.style(d.getDialogPane());

        TextField code = new TextField(ex == null ? "" : ex.getPortCode());
        ComboBox<String> type = new ComboBox<>();
        type.getItems().addAll("AC", "DC");
        type.setValue(ex == null ? "AC" : ex.getChargerType());
        ComboBox<String> connector = new ComboBox<>();
        connector.getItems().addAll(CONNECTORS);
        connector.setValue(ex == null ? "TYPE2" : ex.getConnectorType());
        TextField power = new TextField(ex == null ? "7.4" : String.valueOf(ex.getPowerKw()));
        TextField rate = new TextField(ex == null ? "12.0" : String.valueOf(ex.getBaseRatePerKwh()));
        ComboBox<String> status = new ComboBox<>();
        status.getItems().addAll("AVAILABLE", "MAINTENANCE");
        status.setValue(ex == null ? "AVAILABLE" : ex.getStatus());

        GridPane g = new GridPane();
        g.setHgap(10); g.setVgap(10); g.setPadding(new Insets(10));
        g.addRow(0, new Label("Port code (e.g. A1)"), code);
        g.addRow(1, new Label("Charger type"), type);
        g.addRow(2, new Label("Connector"), connector);
        g.addRow(3, new Label("Power (kW)"), power);
        g.addRow(4, new Label("Base rate (INR/kWh)"), rate);
        g.addRow(5, new Label("Status"), status);
        Label err = new Label();
        err.getStyleClass().add("error-text");
        d.getDialogPane().setContent(new VBox(8, g, err));

        final ChargingPoint[] holder = new ChargingPoint[1];
        ((Button) d.getDialogPane().lookupButton(ButtonType.OK)).addEventFilter(ActionEvent.ACTION, ev -> {
            try {
                String c = code.getText().trim();
                if (c.isEmpty()) throw new IllegalArgumentException("Port code is required.");
                double kw = Double.parseDouble(power.getText().trim());
                double rt = Double.parseDouble(rate.getText().trim());
                if (kw <= 0 || rt <= 0) throw new IllegalArgumentException("Power and rate must be greater than zero.");
                String t = type.getValue(), conn = connector.getValue();
                if ("AC".equals(t) && !"TYPE2".equals(conn)) throw new IllegalArgumentException("AC chargers use the TYPE2 connector.");
                if ("DC".equals(t) && "TYPE2".equals(conn)) throw new IllegalArgumentException("DC fast chargers use CCS2 or CHADEMO.");
                holder[0] = ChargingPoint.create(t, ex == null ? 0 : ex.getId(), stationId, c, conn, kw, rt, status.getValue());
            } catch (NumberFormatException nfe) {
                err.setText("Power and rate must be valid numbers.");
                ev.consume();
            } catch (IllegalArgumentException iae) {
                err.setText(iae.getMessage());
                ev.consume();
            }
        });
        d.setResultConverter(bt -> bt == ButtonType.OK ? holder[0] : null);
        return d.showAndWait();
    }
}
