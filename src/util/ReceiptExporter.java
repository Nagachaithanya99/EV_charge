package util;

import model.ACStandardCharger;
import model.Booking;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Writes a plain-text booking receipt using buffered File I/O. */
public final class ReceiptExporter {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm");

    private ReceiptExporter() { }

    public static void export(Booking b, File file) throws IOException {
        double gstRate = ACStandardCharger.GST_RATE; // same statutory rate for AC and DC
        double gst = b.getTotalCost() * gstRate / (1 + gstRate);
        double subtotal = b.getTotalCost() - gst;

        try (BufferedWriter w = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8)) {
            line(w, "==============================================");
            line(w, "   SMART CITY EV CHARGING - BOOKING RECEIPT");
            line(w, "==============================================");
            line(w, String.format("Receipt No   : EVB-%06d", b.getId()));
            line(w, "Issued On    : " + LocalDateTime.now().format(FMT));
            line(w, "Customer     : " + b.getUserName());
            line(w, "----------------------------------------------");
            line(w, "Station      : " + b.getStationName());
            line(w, "Port         : " + b.getPortCode() + " (" + b.getConnectorType() + ")");
            line(w, "Start        : " + b.getStartTime().format(FMT));
            line(w, "End          : " + b.getEndTime().format(FMT));
            line(w, String.format("Energy       : %.2f kWh", b.getEnergyKwh()));
            line(w, "Status       : " + b.getStatus());
            line(w, "----------------------------------------------");
            line(w, String.format("Subtotal     : INR %10.2f", subtotal));
            line(w, String.format("GST (%.0f%%)    : INR %10.2f", gstRate * 100, gst));
            line(w, String.format("TOTAL        : INR %10.2f", b.getTotalCost()));
            line(w, "==============================================");
            line(w, "Thank you for choosing green mobility!");
        }
    }

    private static void line(BufferedWriter w, String s) throws IOException {
        w.write(s);
        w.newLine();
    }
}
