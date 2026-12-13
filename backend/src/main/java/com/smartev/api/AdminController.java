package com.smartev.api;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final JdbcTemplate db; public AdminController(JdbcTemplate db){this.db=db;}
    @GetMapping("/overview") public Map<String,Object> overview(){return Map.of("stations",num("SELECT COUNT(*) FROM stations"),"activeStations",num("SELECT COUNT(*) FROM stations WHERE status='ACTIVE'"),"availablePorts",num("SELECT COUNT(*) FROM charging_ports WHERE status='AVAILABLE'"),"maintenancePorts",num("SELECT COUNT(*) FROM charging_ports WHERE status='MAINTENANCE'"),"bookings",num("SELECT COUNT(*) FROM bookings"),"pendingBookings",num("SELECT COUNT(*) FROM bookings WHERE status='CONFIRMED'"),"energyKwh",sum("SELECT COALESCE(SUM(energy_kwh),0) FROM bookings WHERE status<>'CANCELLED'"),"revenue",sum("SELECT COALESCE(SUM(total_cost),0) FROM bookings WHERE status<>'CANCELLED'"));}
    @GetMapping("/bookings") public List<Map<String,Object>> bookings(){return db.queryForList("SELECT b.*,u.username,u.full_name,p.port_code,p.connector_type,s.name station_name FROM bookings b JOIN users u ON u.id=b.user_id JOIN charging_ports p ON p.id=b.port_id JOIN stations s ON s.id=p.station_id ORDER BY b.created_at DESC");}
    @GetMapping("/users") public List<Map<String,Object>> users(){return db.queryForList("SELECT id,username,full_name,role FROM users ORDER BY full_name");}
    @GetMapping("/stations") public List<Map<String,Object>> stations(){return db.queryForList("SELECT * FROM stations ORDER BY name");}
    @GetMapping("/ports") public List<Map<String,Object>> ports(){return db.queryForList("SELECT p.*,s.name station_name FROM charging_ports p JOIN stations s ON s.id=p.station_id ORDER BY s.name,p.port_code");}
    @PostMapping("/stations") public Map<String,Object> addStation(@RequestBody Station x){db.update("INSERT INTO stations(name,address,zone,latitude,longitude,status) VALUES(?,?,?,?,?,?)",x.name(),x.address(),x.zone(),x.latitude(),x.longitude(),x.status());return Map.of("id",db.queryForObject("SELECT LAST_INSERT_ID()",Integer.class));}
    @PutMapping("/stations/{id}") public Map<String,String> editStation(@PathVariable int id,@RequestBody Station x){db.update("UPDATE stations SET name=?,address=?,zone=?,latitude=?,longitude=?,status=? WHERE id=?",x.name(),x.address(),x.zone(),x.latitude(),x.longitude(),x.status(),id);return Map.of("status","updated");}
    @DeleteMapping("/stations/{id}") public Map<String,String> deleteStation(@PathVariable int id){db.update("DELETE FROM stations WHERE id=?",id);return Map.of("status","deleted");}
    @PostMapping("/stations/{id}/ports") public Map<String,String> addPort(@PathVariable int id,@RequestBody Port p){db.update("INSERT INTO charging_ports(station_id,port_code,charger_type,connector_type,power_kw,base_rate_per_kwh,status) VALUES(?,?,?,?,?,?,?)",id,p.portCode(),p.chargerType(),p.connectorType(),p.powerKw(),p.baseRatePerKwh(),p.status());return Map.of("status","created");}
    @PutMapping("/ports/{id}") public Map<String,String> editPort(@PathVariable int id,@RequestBody Port p){db.update("UPDATE charging_ports SET port_code=?,charger_type=?,connector_type=?,power_kw=?,base_rate_per_kwh=?,status=? WHERE id=?",p.portCode(),p.chargerType(),p.connectorType(),p.powerKw(),p.baseRatePerKwh(),p.status(),id);return Map.of("status","updated");}
    @PatchMapping("/ports/{id}/status") public Map<String,String> portStatus(@PathVariable int id,@RequestBody Map<String,String> body){db.update("UPDATE charging_ports SET status=? WHERE id=?",body.get("status"),id);return Map.of("status","updated");}
    @DeleteMapping("/ports/{id}") public Map<String,String> deletePort(@PathVariable int id){db.update("DELETE FROM charging_ports WHERE id=?",id);return Map.of("status","deleted");}
    private int num(String sql){return db.queryForObject(sql,Integer.class);}private double sum(String sql){return db.queryForObject(sql,Double.class);}
    public record Station(String name,String address,String zone,double latitude,double longitude,String status){}
    public record Port(String portCode,String chargerType,String connectorType,double powerKw,double baseRatePerKwh,String status){}
}
