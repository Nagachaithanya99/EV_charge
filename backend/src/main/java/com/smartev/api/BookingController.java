package com.smartev.api;

import exception.IncompatibleConnectorException;
import exception.InvalidTimeRangeException;
import exception.SlotAlreadyBookedException;
import exception.StationMaintenanceException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import model.ChargingPoint;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
    private final JdbcTemplate db; public BookingController(JdbcTemplate db){this.db=db;}
    public record CreateBooking(int portId,String vehicleConnector,LocalDateTime startTime,LocalDateTime endTime,double energyKwh){}
    @GetMapping("/mine") public List<Map<String,Object>> mine(Authentication auth){int id=(int)auth.getDetails();finishExpired();return db.queryForList("SELECT b.*,p.port_code,p.connector_type,s.name station_name,s.address,s.zone,s.latitude,s.longitude FROM bookings b JOIN charging_ports p ON p.id=b.port_id JOIN stations s ON s.id=p.station_id WHERE b.user_id=? ORDER BY b.start_time DESC",id);}
    @PostMapping @ResponseStatus(HttpStatus.CREATED) @Transactional public Map<String,Object> create(@RequestBody CreateBooking req,Authentication auth) throws Exception {
        if(req.startTime()==null||req.endTime()==null||!req.endTime().isAfter(req.startTime())||req.startTime().isBefore(LocalDateTime.now()))throw new InvalidTimeRangeException("Choose a future start time and an end time after it.");
        long mins=Duration.between(req.startTime(),req.endTime()).toMinutes();if(mins<15||mins>480)throw new InvalidTimeRangeException("Booking duration must be between 15 minutes and 8 hours.");
        var rows=db.query("SELECT p.*,s.status station_status,s.name station_name FROM charging_ports p JOIN stations s ON s.id=p.station_id WHERE p.id=? FOR UPDATE",(r,n)->Map.<String,Object>of("id",r.getInt("id"),"stationId",r.getInt("station_id"),"portCode",r.getString("port_code"),"chargerType",r.getString("charger_type"),"connector",r.getString("connector_type"),"power",r.getDouble("power_kw"),"rate",r.getDouble("base_rate_per_kwh"),"status",r.getString("status"),"stationStatus",r.getString("station_status"),"station",r.getString("station_name")),req.portId());
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Charging port was not found.");var p=rows.get(0);
        if(!"ACTIVE".equals(p.get("stationStatus"))||!"AVAILABLE".equals(p.get("status")))throw new StationMaintenanceException("Station or port is under maintenance.");
        if(req.vehicleConnector()==null||!req.vehicleConnector().equalsIgnoreCase((String)p.get("connector")))throw new IncompatibleConnectorException("Vehicle connector does not match this port.");
        var port=ChargingPoint.create((String)p.get("chargerType"),(int)p.get("id"),(int)p.get("stationId"),(String)p.get("portCode"),(String)p.get("connector"),(double)p.get("power"),(double)p.get("rate"),(String)p.get("status"));
        if(req.energyKwh()<=0||port.estimateChargeMinutes(req.energyKwh())>mins)throw new InvalidTimeRangeException("The selected duration is too short for the requested energy.");
        Integer overlaps=db.queryForObject("SELECT COUNT(*) FROM bookings WHERE port_id=? AND status='CONFIRMED' AND start_time < ? AND end_time > ?",Integer.class,req.portId(),Timestamp.valueOf(req.endTime()),Timestamp.valueOf(req.startTime()));
        if(overlaps!=null&&overlaps>0)throw new SlotAlreadyBookedException("This port is already booked during that time.");
        double cost=port.calculateChargingCost(req.energyKwh(),req.startTime());
        db.update("INSERT INTO bookings(user_id,port_id,start_time,end_time,energy_kwh,total_cost,status) VALUES(?,?,?,?,?,?,'CONFIRMED')",(int)auth.getDetails(),req.portId(),Timestamp.valueOf(req.startTime()),Timestamp.valueOf(req.endTime()),req.energyKwh(),cost);
        Integer id=db.queryForObject("SELECT LAST_INSERT_ID()",Integer.class);return Map.of("id",id,"totalCost",cost,"status","CONFIRMED");
    }
    @PostMapping("/{id}/cancel") public Map<String,Object> cancel(@PathVariable int id,Authentication auth){int changed=db.update("UPDATE bookings SET status='CANCELLED' WHERE id=? AND user_id=? AND status='CONFIRMED' AND start_time>?",id,(int)auth.getDetails(),Timestamp.valueOf(LocalDateTime.now()));if(changed==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Booking cannot be cancelled; it may have started or changed status.");return Map.of("status","CANCELLED");}
    private void finishExpired(){db.update("UPDATE bookings SET status='COMPLETED' WHERE status='CONFIRMED' AND end_time<?",Timestamp.valueOf(LocalDateTime.now()));}
}
