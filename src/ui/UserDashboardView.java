package ui;

import dao.BookingDAO;
import dao.PortDAO;
import dao.StationDAO;
import exception.IncompatibleConnectorException;
import exception.InvalidTimeRangeException;
import exception.SlotAlreadyBookedException;
import exception.StationMaintenanceException;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import model.Booking;
import model.ChargingPoint;
import model.ChargingStation;
import model.User;
import util.DistanceUtil;
import util.ReceiptExporter;

import java.io.File;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;

/** Customer dashboard: find stations, book a port, manage bookings, export receipts. */
public class UserDashboardView {

    private static final String[] CONNECTORS = {"TYPE2", "CCS2", "CHADEMO"};

    private final User user;
    private final StationDAO stationDao = new StationDAO();
    private final PortDAO portDao = new PortDAO();
    private final BookingDAO bookingDao = new BookingDAO();
    private final BorderPane root = new BorderPane();

    // Search filters
    private final ComboBox<String> zoneBox = new ComboBox<>();
    private final ComboBox<String> connectorBox = new ComboBox<>();
    private final ComboBox<String> locationBox = new ComboBox<>();

    // Tables
    private final ObservableList<ChargingStation> stationItems = FXCollections.observableArrayList();
    private final ObservableList<ChargingPoint> portItems = FXCollections.observableArrayList();
    private final ObservableList<Booking> bookingItems = FXCollections.observableArrayList();
    private final TableView<ChargingStation> stationTable = Fx.table("No stations found - adjust the filters and search again.");
    private final TableView<ChargingPoint> portTable = Fx.table("Select a station to see its ports.");
    private final TableView<Booking> bookingTable = Fx.table("You have no bookings yet.");

    // Booking form
    private final DatePicker datePicker = new DatePicker();
    private final Spinner<Integer> hourSpin = new Spinner<>(0, 23, 12);
    private final Spinner<Integer> minSpin = new Spinner<>(0, 59, 0, 15);
    private final Spinner<Integer> durationSpin = new Spinner<>(15, BookingDAO.MAX_DURATION_MINUTES, 90, 15);
    private final Spinner<Double> kwhSpin = new Spinner<>(1.0, 150.0, 20.0, 1.0);
    private final ComboBox<String> vehicleBox = new ComboBox<>();
    private final Label badge = new Label();
    private final Label previewCost = new Label();
    private final Label previewMeta = new Label();
    private final Label previewWarn = new Label();
    private final Button confirmBtn = new Button("Confirm Booking");
    private final Canvas tripMap = new Canvas(520, 190);
    private List<ChargingStation> mapStations = List.of();
    private final CategoryAxis energyXAxis = new CategoryAxis();
    private final NumberAxis energyYAxis = new NumberAxis();
    private final BarChart<String, Number> energyChart = new BarChart<>(energyXAxis, energyYAxis);

    // Stat cards
    private final Fx.StatCard stationsCard = new Fx.StatCard("STATIONS NEARBY");
    private final Fx.StatCard freePortsCard = new Fx.StatCard("FREE PORTS");
    private final Fx.StatCard totalCard = new Fx.StatCard("MY BOOKINGS");
    private final Fx.StatCard upcomingCard = new Fx.StatCard("UPCOMING");
    private final Fx.StatCard spentCard = new Fx.StatCard("TOTAL SPENT");

    public UserDashboardView(User user) {
        this.user = user;
        root.setTop(buildHeader());

        TabPane tabs = new TabPane(tab("Find & Book", buildFindPane()), tab("My Trips", buildBookingsPane()));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("content-tabs");
        root.setLeft(buildSidebar(tabs));
        root.setCenter(tabs);
        root.getStyleClass().addAll("dashboard-root", "user-dashboard");

        setupFormDefaults();
        buildTables();
        loadZones();
        searchStations();
        loadMyBookings();
        Async.run(stationDao::findAll, stations -> {
            mapStations = stations;
            drawTripMap();
        });
        updatePreview();
    }

    public BorderPane getRoot() { return root; }

    // ------------------------------------------------------------------ layout

    private Tab tab(String title, Region content) {
        Tab t = new Tab(title, content);
        t.setClosable(false);
        return t;
    }

    private HBox buildHeader() {
        Label title = new Label("\u26A1 EV Charging");
        title.getStyleClass().add("header-title");
        Label sub = new Label("Welcome, " + user.getFullName());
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
        return bar;
    }

    private VBox buildSidebar(TabPane tabs) {
        Label brand = new Label("VOLT\nCHARGE");
        brand.getStyleClass().add("sidebar-brand");
        Label caption = new Label("YOUR SPACE");
        caption.getStyleClass().add("sidebar-caption");
        Button discover = navButton("⌕   Find a charger", 0, tabs);
        Button trips = navButton("↗   My trips", 1, tabs);
        VBox links = new VBox(8, discover, trips);
        Label who = new Label(user.getFullName());
        who.getStyleClass().add("sidebar-user");
        Label role = new Label("EV DRIVER");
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

    private static VBox labeled(String label, Region control) {
        Label l = new Label(label);
        l.getStyleClass().add("field-label");
        return new VBox(4, l, control);
    }

    private VBox buildFindPane() {
        zoneBox.getItems().add("All Zones");
        connectorBox.getItems().add("Any");
        connectorBox.getItems().addAll(CONNECTORS);
        locationBox.getItems().addAll(DistanceUtil.LANDMARKS.keySet());
        zoneBox.getSelectionModel().selectFirst();
        connectorBox.getSelectionModel().selectFirst();
        locationBox.getSelectionModel().selectFirst();
        vehicleBox.getItems().addAll(CONNECTORS);
        vehicleBox.getSelectionModel().selectFirst();

        Button search = new Button("Search Nearest");
        search.getStyleClass().add("primary-button");
        search.setOnAction(e -> searchStations());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox filters = new HBox(14, labeled("ZONE", zoneBox), labeled("CONNECTOR", connectorBox),
                labeled("MY LOCATION", locationBox), search, spacer, stationsCard, freePortsCard);
        filters.setAlignment(Pos.BOTTOM_LEFT);

        VBox stationBox = section("Nearest available stations", stationTable);
        VBox portBox = section("Charging ports at the selected station", portTable);
        SplitPane split = new SplitPane(stationBox, portBox);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.5);
        VBox.setVgrow(split, Priority.ALWAYS);

        // Booking form
        Fx.commitOnFocusLost(hourSpin);
        Fx.commitOnFocusLost(minSpin);
        Fx.commitOnFocusLost(durationSpin);
        Fx.commitOnFocusLost(kwhSpin);
        hourSpin.setPrefWidth(80);
        minSpin.setPrefWidth(80);
        durationSpin.setPrefWidth(100);
        kwhSpin.setPrefWidth(100);
        hourSpin.getValueFactory().setWrapAround(true);
        minSpin.getValueFactory().setWrapAround(true);

        confirmBtn.getStyleClass().add("primary-button");
        confirmBtn.setOnAction(e -> confirmBooking());
        FlowPane form = new FlowPane(14, 8,
                labeled("DATE", datePicker), labeled("HOUR", hourSpin), labeled("MINUTE", minSpin),
                labeled("DURATION (MIN)", durationSpin), labeled("ENERGY (KWH)", kwhSpin),
                labeled("MY VEHICLE CONNECTOR", vehicleBox), labeled(" ", confirmBtn));

        previewCost.getStyleClass().add("preview-cost");
        previewMeta.getStyleClass().add("muted");
        previewWarn.getStyleClass().add("error-text");
        previewMeta.setWrapText(true);
        HBox costRow = new HBox(12, previewCost, badge);
        costRow.setAlignment(Pos.CENTER_LEFT);
        Label bookTitle = new Label("Book the selected port");
        bookTitle.getStyleClass().add("section-title");
        VBox bookingCard = new VBox(8, bookTitle, form, costRow, previewMeta, previewWarn);
        bookingCard.getStyleClass().add("card");
        Fx.addHoverMotion(bookingCard);
        Fx.animateEntrance(bookingCard, 140);

        VBox pane = new VBox(12, filters, split, bookingCard);
        pane.setPadding(new Insets(14));
        Fx.animateEntrance(filters, 50);
        Fx.animateEntrance(split, 100);
        return pane;
    }

    private VBox buildBookingsPane() {
        Button refresh = new Button("Refresh");
        refresh.getStyleClass().add("secondary-button");
        refresh.setOnAction(e -> loadMyBookings());
        Button cancel = new Button("Cancel Selected");
        cancel.getStyleClass().add("danger-button");
        cancel.setOnAction(e -> cancelSelected());
        Button export = new Button("Export Receipt (.txt)");
        export.getStyleClass().add("primary-button");
        export.setOnAction(e -> exportReceipt());
        HBox buttons = new HBox(10, refresh, cancel, export);
        HBox stats = new HBox(14, totalCard, upcomingCard, spentCard);

        Label mapTitle = new Label("Your charging route");
        mapTitle.getStyleClass().add("section-title");
        Label mapHint = new Label("A trip view built from your saved station bookings");
        mapHint.getStyleClass().add("muted");
        VBox mapCard = new VBox(7, mapTitle, mapHint, tripMap);
        mapCard.getStyleClass().addAll("card", "map-card");
        mapCard.widthProperty().addListener((o, oldWidth, newWidth) -> {
            tripMap.setWidth(Math.max(400, newWidth.doubleValue() - 34));
            drawTripMap();
        });
        Fx.addHoverMotion(mapCard);
        energyXAxis.setLabel("Recent booked trips");
        energyYAxis.setLabel("Energy (kWh)");
        energyChart.setTitle("Energy use");
        energyChart.setLegendVisible(false);
        energyChart.setAnimated(false);
        energyChart.setMinHeight(190);
        energyChart.setPrefWidth(290);
        VBox analyticsCard = new VBox(7, energyChart);
        analyticsCard.getStyleClass().add("card");
        analyticsCard.setPrefWidth(330);
        HBox tripOverview = new HBox(12, mapCard, analyticsCard);
        HBox.setHgrow(mapCard, Priority.ALWAYS);
        VBox.setVgrow(tripOverview, Priority.NEVER);
        drawTripMap();

        VBox table = section("My bookings", bookingTable);
        VBox.setVgrow(table, Priority.ALWAYS);
        VBox pane = new VBox(12, stats, tripOverview, buttons, table);
        pane.setPadding(new Insets(14));
        Fx.animateEntrance(stats, 40);
        Fx.animateEntrance(table, 100);
        return pane;
    }

    private VBox section(String title, TableView<?> table) {
        Label l = new Label(title);
        l.getStyleClass().add("section-title");
        VBox box = new VBox(8, l, table);
        box.getStyleClass().add("card");
        Fx.addHoverMotion(box);
        VBox.setVgrow(table, Priority.ALWAYS);
        return box;
    }

    private void buildTables() {
        stationTable.setItems(stationItems);
        stationTable.getColumns().add(Fx.col("Station", (ChargingStation s) -> s.getName()));
        stationTable.getColumns().add(Fx.col("Zone", (ChargingStation s) -> s.getZone()));
        stationTable.getColumns().add(Fx.col("Address", (ChargingStation s) -> s.getAddress()));
        stationTable.getColumns().add(Fx.col("Distance (km)", (ChargingStation s) -> String.format("%.2f", s.getDistanceKm())));
        stationTable.getColumns().add(Fx.col("Free ports", (ChargingStation s) -> String.valueOf(s.getAvailablePorts())));
        stationTable.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> loadPorts());

        portTable.setItems(portItems);
        portTable.getColumns().add(Fx.col("Port", (ChargingPoint p) -> p.getPortCode()));
        portTable.getColumns().add(Fx.col("Charger", (ChargingPoint p) -> p.getChargerType()));
        portTable.getColumns().add(Fx.col("Connector", (ChargingPoint p) -> p.getConnectorType()));
        portTable.getColumns().add(Fx.col("Power (kW)", (ChargingPoint p) -> String.valueOf(p.getPowerKw())));
        portTable.getColumns().add(Fx.col("Rate / kWh", (ChargingPoint p) -> Fx.money(p.getBaseRatePerKwh())));
        portTable.getColumns().add(Fx.statusCol("Status", (ChargingPoint p) -> p.getStatus()));
        portTable.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> updatePreview());

        bookingTable.setItems(bookingItems);
        bookingTable.getColumns().add(Fx.col("ID", (Booking b) -> String.valueOf(b.getId())));
        bookingTable.getColumns().add(Fx.col("Station", (Booking b) -> b.getStationName()));
        bookingTable.getColumns().add(Fx.col("Port", (Booking b) -> b.getPortCode()));
        bookingTable.getColumns().add(Fx.col("Connector", (Booking b) -> b.getConnectorType()));
        bookingTable.getColumns().add(Fx.col("Start", (Booking b) -> b.getStartTime().format(Fx.DT)));
        bookingTable.getColumns().add(Fx.col("End", (Booking b) -> b.getEndTime().format(Fx.DT)));
        bookingTable.getColumns().add(Fx.col("kWh", (Booking b) -> String.valueOf(b.getEnergyKwh())));
        bookingTable.getColumns().add(Fx.col("Cost", (Booking b) -> Fx.money(b.getTotalCost())));
        bookingTable.getColumns().add(Fx.statusCol("Status", (Booking b) -> b.getStatus()));
    }

    private void setupFormDefaults() {
        LocalDateTime def = LocalDateTime.now().plusHours(1);
        datePicker.setValue(def.toLocalDate());
        hourSpin.getValueFactory().setValue(def.getHour());
        minSpin.getValueFactory().setValue((def.getMinute() / 15) * 15);
        datePicker.valueProperty().addListener((o, a, b) -> updatePreview());
        hourSpin.valueProperty().addListener((o, a, b) -> updatePreview());
        minSpin.valueProperty().addListener((o, a, b) -> updatePreview());
        durationSpin.valueProperty().addListener((o, a, b) -> updatePreview());
        kwhSpin.valueProperty().addListener((o, a, b) -> updatePreview());
    }

    // ------------------------------------------------------------------ data loading (background threads)

    private void loadZones() {
        Async.run(stationDao::findZones, zones -> zoneBox.getItems().addAll(zones));
    }

    private void searchStations() {
        String zone = zoneBox.getSelectionModel().getSelectedIndex() <= 0 ? null : zoneBox.getValue();
        String connector = connectorBox.getSelectionModel().getSelectedIndex() <= 0 ? null : connectorBox.getValue();
        if (connector != null) vehicleBox.setValue(connector);
        double[] loc = DistanceUtil.LANDMARKS.get(locationBox.getValue());
        Async.run(() -> stationDao.findNearestAvailable(zone, connector, loc[0], loc[1]), list -> {
            stationItems.setAll(list);
            portItems.clear();
            stationsCard.set(String.valueOf(list.size()));
            freePortsCard.set(String.valueOf(list.stream().mapToInt(ChargingStation::getAvailablePorts).sum()));
            if (list.isEmpty()) Fx.info("No stations with available ports match your filters.");
            else stationTable.getSelectionModel().selectFirst();
            updatePreview();
        });
    }

    private void loadPorts() {
        ChargingStation s = stationTable.getSelectionModel().getSelectedItem();
        if (s == null) { portItems.clear(); updatePreview(); return; }
        String connector = connectorBox.getSelectionModel().getSelectedIndex() <= 0 ? null : connectorBox.getValue();
        Async.run(() -> PortDAO.filterByConnector(portDao.findByStation(s.getId()), connector), list -> {
            portItems.setAll(list);
            updatePreview();
        });
    }

    private void loadMyBookings() {
        Async.run(() -> bookingDao.findByUser(user.getId()), list -> {
            bookingItems.setAll(list);
            drawTripMap();
            updateEnergyChart();
            LocalDateTime now = LocalDateTime.now();
            totalCard.set(String.valueOf(list.size()));
            upcomingCard.set(String.valueOf(list.stream()
                    .filter(b -> Booking.CONFIRMED.equals(b.getStatus()) && b.getStartTime().isAfter(now)).count()));
            spentCard.set(Fx.money(BookingDAO.totalRevenue(list)));
        });
    }

    /** Schematic route view using the booked stations' real database coordinates. */
    private void drawTripMap() {
        GraphicsContext g = tripMap.getGraphicsContext2D();
        double w = tripMap.getWidth(), h = tripMap.getHeight();
        g.setFill(Color.web("#111713"));
        g.fillRoundRect(0, 0, w, h, 16, 16);
        g.setStroke(Color.web("#26352d"));
        g.setLineWidth(1);
        for (int x = 24; x < w; x += 38) g.strokeLine(x, 0, x, h);
        for (int y = 18; y < h; y += 34) g.strokeLine(0, y, w, y);
        g.setStroke(Color.web("#33443a"));
        g.setLineWidth(4);
        g.strokeRoundRect(25, 25, w - 50, h - 50, 50, 50);
        if (bookingItems.isEmpty() || mapStations.isEmpty()) {
            g.setFill(Color.web("#a1afa5"));
            g.setFont(Font.font("Segoe UI", 14));
            g.fillText(bookingItems.isEmpty() ? "Your booked station stops will appear here" : "Loading station locations…", 28, h / 2);
            return;
        }
        List<Booking> trips = new ArrayList<>(bookingItems);
        trips.sort(Comparator.comparing(Booking::getStartTime));
        if (trips.size() > 8) trips = new ArrayList<>(trips.subList(trips.size() - 8, trips.size()));
        double minLat = mapStations.stream().mapToDouble(ChargingStation::getLatitude).min().orElse(12.8);
        double maxLat = mapStations.stream().mapToDouble(ChargingStation::getLatitude).max().orElse(13.1);
        double minLon = mapStations.stream().mapToDouble(ChargingStation::getLongitude).min().orElse(77.5);
        double maxLon = mapStations.stream().mapToDouble(ChargingStation::getLongitude).max().orElse(77.8);
        double latRange = Math.max(.02, maxLat - minLat);
        double lonRange = Math.max(.02, maxLon - minLon);
        double[] xs = new double[trips.size()];
        double[] ys = new double[trips.size()];
        for (int i = 0; i < trips.size(); i++) {
            Booking trip = trips.get(i);
            ChargingStation station = mapStations.stream().filter(s -> s.getName().equals(trip.getStationName())).findFirst().orElse(null);
            if (station == null) { xs[i] = 34; ys[i] = h / 2; continue; }
            xs[i] = 32 + ((station.getLongitude() - minLon) / lonRange) * (w - 64);
            ys[i] = 28 + ((maxLat - station.getLatitude()) / latRange) * (h - 56);
        }
        g.setStroke(Color.web("#19c37d"));
        g.setLineWidth(3);
        for (int i = 1; i < trips.size(); i++) g.strokeLine(xs[i - 1], ys[i - 1], xs[i], ys[i]);
        for (int i = 0; i < trips.size(); i++) {
            Booking trip = trips.get(i);
            g.setFill(Color.web(i == 0 ? "#d4af37" : "#35e0a1"));
            g.fillOval(xs[i] - 7, ys[i] - 7, 14, 14);
            g.setStroke(Color.web("#101511"));
            g.setLineWidth(2);
            g.strokeOval(xs[i] - 7, ys[i] - 7, 14, 14);
            g.setFill(Color.web("#f5f7f5"));
            g.setFont(Font.font("Segoe UI", 10));
            String station = trip.getStationName();
            if (station.length() > 22) station = station.substring(0, 20) + "…";
            g.fillText(station, Math.max(8, Math.min(w - 180, xs[i] - 12)), ys[i] + (i % 2 == 0 ? -13 : 23));
        }
    }

    private void updateEnergyChart() {
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        int count = Math.min(6, bookingItems.size());
        for (int i = count - 1; i >= 0; i--) {
            Booking b = bookingItems.get(i);
            String date = b.getStartTime().toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd MMM"));
            series.getData().add(new XYChart.Data<>(date, b.getEnergyKwh()));
        }
        energyChart.getData().setAll(series);
    }

    // ------------------------------------------------------------------ booking

    private LocalDateTime startTime() {
        LocalDate d = datePicker.getValue() != null ? datePicker.getValue() : LocalDate.now();
        return LocalDateTime.of(d, LocalTime.of(hourSpin.getValue(), minSpin.getValue()));
    }

    private int duration() { return durationSpin.getValue(); }
    private double kwh() { return kwhSpin.getValue(); }

    /** Live dynamic-tariff preview (peak vs off-peak, GST, charge time, window). */
    private void updatePreview() {
        ChargingPoint p = portTable.getSelectionModel().getSelectedItem();
        badge.getStyleClass().removeAll("badge-peak", "badge-offpeak");
        if (p == null) {
            previewCost.setText("Select a charging port to preview the cost.");
            previewMeta.setText("");
            previewWarn.setText("");
            badge.setVisible(false);
            return;
        }
        LocalDateTime start = startTime();
        boolean peak = ChargingPoint.isPeakHour(start);
        double cost = p.calculateChargingCost(kwh(), start);
        int mins = p.estimateChargeMinutes(kwh());

        badge.setVisible(true);
        badge.setText(peak ? "PEAK TARIFF" : "OFF-PEAK");
        badge.getStyleClass().add(peak ? "badge-peak" : "badge-offpeak");
        previewCost.setText("Estimated cost: " + Fx.money(cost));
        previewMeta.setText(String.format("%s%.2f/kWh base  \u2022  %.0f%% GST included  \u2022  charge time \u2248 %d min  \u2022  slot %s \u2192 %s",
                Fx.RUPEE, p.getBaseRatePerKwh(), p.getGstRate() * 100, mins,
                start.format(Fx.DT), start.plusMinutes(duration()).format(Fx.DT)));
        previewWarn.setText(mins > duration() ? "\u26A0 The booked window is too short for this energy - extend the duration." : "");
    }

    private void confirmBooking() {
        ChargingPoint p = portTable.getSelectionModel().getSelectedItem();
        if (p == null) { Fx.warn("Please select a charging port first."); return; }
        if (!p.isBookable()) { Fx.error("Port " + p.getPortCode() + " is under maintenance and cannot be booked."); return; }

        LocalDateTime start = startTime();
        LocalDateTime end = start.plusMinutes(duration());
        String vehicle = vehicleBox.getValue();
        double energy = kwh();
        double cost = p.calculateChargingCost(energy, start);
        if (!Fx.confirm(String.format("Book port %s%nfrom %s to %s for %.1f kWh?%nEstimated total: %s",
                p.getPortCode(), start.format(Fx.DT), end.format(Fx.DT), energy, Fx.money(cost)))) return;

        confirmBtn.setDisable(true);
        Async.run(() -> bookingDao.createBooking(user.getId(), p, vehicle, start, end, energy),
                b -> {
                    confirmBtn.setDisable(false);
                    Fx.info("Booking confirmed!\nBooking ID: " + b.getId() + "\nTotal: " + Fx.money(b.getTotalCost()));
                    loadMyBookings();
                    searchStations();
                },
                err -> {
                    confirmBtn.setDisable(false);
                    if (err instanceof InvalidTimeRangeException) Fx.error("Invalid time range: " + err.getMessage());
                    else if (err instanceof SlotAlreadyBookedException) Fx.error("Slot unavailable: " + err.getMessage());
                    else if (err instanceof StationMaintenanceException) Fx.error("Maintenance: " + err.getMessage());
                    else if (err instanceof IncompatibleConnectorException) Fx.error("Incompatible connector: " + err.getMessage());
                    else Fx.showThrowable(err);
                });
    }

    // ------------------------------------------------------------------ my bookings

    private Booking selectedBooking() {
        Booking b = bookingTable.getSelectionModel().getSelectedItem();
        if (b == null) Fx.warn("Please select a booking from the table first.");
        return b;
    }

    private void cancelSelected() {
        Booking b = selectedBooking();
        if (b == null) return;
        if (!Booking.CONFIRMED.equals(b.getStatus())) {
            Fx.error("Only CONFIRMED bookings can be cancelled (this one is " + b.getStatus() + ").");
            return;
        }
        if (!Fx.confirm("Cancel booking #" + b.getId() + "?")) return;
        Async.run(() -> bookingDao.cancelBooking(b.getId(), user.getId()), ok -> {
            if (ok) Fx.info("Booking #" + b.getId() + " cancelled.");
            else Fx.error("This booking can no longer be cancelled (it may have already started).");
            loadMyBookings();
        });
    }

    private void exportReceipt() {
        Booking b = selectedBooking();
        if (b == null) return;
        if (Booking.CANCELLED.equals(b.getStatus())) {
            Fx.error("Receipts are not available for cancelled bookings.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save receipt");
        chooser.setInitialFileName("receipt_booking_" + b.getId() + ".txt");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Text files (*.txt)", "*.txt"));
        File f = chooser.showSaveDialog(root.getScene().getWindow());
        if (f == null) return;
        File target = f.getName().toLowerCase().endsWith(".txt") ? f : new File(f.getParentFile(), f.getName() + ".txt");
        Async.run(() -> { ReceiptExporter.export(b, target); return target; },
                file -> Fx.info("Receipt saved to:\n" + file.getAbsolutePath()),
                err -> Fx.error("Could not write receipt: " + err.getMessage()));
    }
}
