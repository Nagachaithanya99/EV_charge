package com.smartev.api;

import java.util.List;
import java.util.Map;
import java.time.LocalDate;
import java.sql.Timestamp;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class StationController {
    private final JdbcTemplate db; public StationController(JdbcTemplate db){this.db=db;}
    @GetMapping("/health") public Map<String,String> health(){return Map.of("status","ok");}
    @GetMapping("/stations") public List<Map<String,Object>> stations(@RequestParam(required=false) String zone,@RequestParam(required=false) String connector,@RequestParam(required=false) Double lat,@RequestParam(required=false) Double lon){
        String sql="SELECT s.id,s.name,s.address,s.zone,s.latitude,s.longitude,s.status,COUNT(p.id) availablePorts FROM stations s LEFT JOIN charging_ports p ON p.station_id=s.id AND p.status='AVAILABLE' AND (? IS NULL OR p.connector_type=?) WHERE s.status='ACTIVE' AND (? IS NULL OR s.zone=?) GROUP BY s.id HAVING COUNT(p.id)>0";
        var rows=db.queryForList(sql,connector,connector,zone,zone);
        if(lat!=null&&lon!=null) rows.sort(java.util.Comparator.comparingDouble(r->distance(lat,lon,((Number)r.get("latitude")).doubleValue(),((Number)r.get("longitude")).doubleValue())));
        else rows.sort(java.util.Comparator.comparing(r->r.get("name").toString(),String.CASE_INSENSITIVE_ORDER));
        rows.forEach(r->{if(lat!=null&&lon!=null)r.put("distanceKm",distance(lat,lon,((Number)r.get("latitude")).doubleValue(),((Number)r.get("longitude")).doubleValue()));}); return rows;
    }
    @GetMapping("/stations/{id}/ports") public List<Map<String,Object>> ports(@PathVariable int id,@RequestParam(required=false) String connector){return db.queryForList("SELECT id,station_id,port_code,charger_type,connector_type,power_kw,base_rate_per_kwh,status FROM charging_ports WHERE station_id=? AND (? IS NULL OR connector_type=?) ORDER BY port_code",id,connector,connector);}
    @GetMapping("/stations/{stationId}/ports/{portId}/availability") public List<Map<String,String>> availability(@PathVariable int stationId,@PathVariable int portId,@RequestParam LocalDate date){
        Integer belongs=db.queryForObject("SELECT COUNT(*) FROM charging_ports WHERE id=? AND station_id=?",Integer.class,portId,stationId);
        if(belongs==null||belongs==0)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Port was not found at this station.");
        Timestamp dayStart=Timestamp.valueOf(date.atStartOfDay()),dayEnd=Timestamp.valueOf(date.plusDays(1).atStartOfDay());
        return db.query("SELECT start_time,end_time FROM bookings WHERE port_id=? AND status='CONFIRMED' AND start_time < ? AND end_time > ? ORDER BY start_time",(r,n)->Map.of("startTime",r.getTimestamp("start_time").toLocalDateTime().toString(),"endTime",r.getTimestamp("end_time").toLocalDateTime().toString()),portId,dayEnd,dayStart);
    }
    private static double distance(double a,double b,double c,double d){double x=Math.toRadians(c-a),y=Math.toRadians(d-b),h=Math.sin(x/2)*Math.sin(x/2)+Math.cos(Math.toRadians(a))*Math.cos(Math.toRadians(c))*Math.sin(y/2)*Math.sin(y/2);return 6371.0088*2*Math.atan2(Math.sqrt(h),Math.sqrt(1-h));}
}
