import { useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import * as maplibregl from 'maplibre-gl'
import maplibreWorkerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url'
import 'maplibre-gl/dist/maplibre-gl.css'
import { ArrowRight, BatteryCharging, CalendarDays, CarFront, ChevronDown, CircleHelp, Expand, Leaf, MapPin, RotateCcw, Route, Zap } from 'lucide-react'
import './trips.css'

const apiBase = import.meta.env.VITE_API_URL || 'http://localhost:8080/api'
const vectorStyle = 'https://tiles.openfreemap.org/styles/dark'
maplibregl.setWorkerUrl(maplibreWorkerUrl)
const dateValue = value => value ? new Date(String(value).replace(' ', 'T')) : null
const formatDate = value => { const date=dateValue(value);return date&&!Number.isNaN(date.getTime())?date.toLocaleString('en-IN',{weekday:'short',day:'numeric',month:'short',hour:'numeric',minute:'2-digit'}):'Time unavailable' }
const upcoming = booking => booking.status==='CONFIRMED' && dateValue(booking.end_time)>=new Date()
const coords = booking => {if(booking?.latitude==null||booking?.longitude==null||String(booking.latitude).trim()===''||String(booking.longitude).trim()==='')return null;const lat=Number(booking.latitude),lon=Number(booking.longitude);return Number.isFinite(lat)&&Number.isFinite(lon)&&Math.abs(lat)<=90&&Math.abs(lon)<=180&&(lat!==0||lon!==0)?[lon,lat]:null}

function makeForestPattern(){const size=32,canvas=document.createElement('canvas');canvas.width=size;canvas.height=size;const context=canvas.getContext('2d');if(!context)return null;context.fillStyle='#19251d';context.fillRect(0,0,size,size);for(let y=0;y<size;y+=4){for(let x=0;x<size;x+=4){const n=(x*17+y*31+x*y*7)%13;if(n<6){context.fillStyle=n%2?'#263a2a':'#30422e';context.fillRect(x+(n%3),y+(n%2),2,2)}}}return context.getImageData(0,0,size,size)}

function TripsMap({bookings,selected,setSelected}){
  const containerRef=useRef(null),mapRef=useRef(null),markersRef=useRef([]),selectedRef=useRef(selected)
  const [mapReady,setMapReady]=useState(false),[mapError,setMapError]=useState(''),[fullscreen,setFullscreen]=useState(false),[chargerType,setChargerType]=useState('')
  selectedRef.current=selected
  const validBookings=useMemo(()=>bookings.map(booking=>({booking,point:coords(booking)})).filter(item=>item.point),[bookings])
  const locations=useMemo(()=>{const grouped=new Map();validBookings.forEach(({booking,point})=>{const key=`${booking.station_name}|${booking.address}|${point.join(',')}`;if(!grouped.has(key))grouped.set(key,{name:booking.station_name,address:booking.address,point,bookings:[]});grouped.get(key).bookings.push(booking)});return [...grouped.values()]},[validBookings])

  useEffect(()=>{
    if(!containerRef.current||!locations.length)return
    let map
    try{
      const start=coords(selectedRef.current)||locations[0].point
      map=new maplibregl.Map({container:containerRef.current,style:vectorStyle,center:start,zoom:13.4,pitch:52,bearing:-12,maxPitch:70,antialias:true,attributionControl:{customAttribution:'© OpenStreetMap contributors · OpenFreeMap'},dragRotate:true,touchPitch:true})
      mapRef.current=map
      map.setMissingStyleImageResolver(async id=>{if(id!=='wood-pattern'||map.hasImage(id))return;const image=makeForestPattern();if(image)map.addImage(id,image,{pixelRatio:1})})
      map.addControl(new maplibregl.NavigationControl({showZoom:true,showCompass:true,visualizePitch:true}),'top-right')
      map.addControl(new maplibregl.ScaleControl({maxWidth:100,unit:'metric'}),'bottom-left')
      map.on('load',()=>{
        try{
          const style=map.getStyle()
          const vectorSource=Object.entries(style.sources||{}).find(([id,source])=>source.type==='vector'&&(id==='openmaptiles'||String(source.url||'').includes('openfreemap')))
          if(vectorSource&&!map.getLayer('trips-buildings-3d')){
            const buildingIndex=style.layers.findIndex(layer=>layer.id==='building'&&layer.type==='fill')
            const before=buildingIndex>=0?style.layers[buildingIndex+1]?.id:style.layers.find(layer=>layer.type==='symbol')?.id
            map.addLayer({id:'trips-buildings-3d',type:'fill-extrusion',source:vectorSource[0],'source-layer':'building',minzoom:12,paint:{'fill-extrusion-color':['interpolate',['linear'],['coalesce',['to-number',['get','render_height']],6],0,'#222e35',80,'#64747b'],'fill-extrusion-height':['interpolate',['linear'],['zoom'],12,0,14,['coalesce',['to-number',['get','render_height']],['to-number',['get','height']],6]],'fill-extrusion-base':['coalesce',['to-number',['get','render_min_height']],0],'fill-extrusion-opacity':.88,'fill-extrusion-vertical-gradient':true}},before)
          }
          const dem=Object.entries(style.sources||{}).find(([,source])=>source.type==='raster-dem')
          if(dem)map.setTerrain({source:dem[0],exaggeration:1.08})
          setMapReady(true)
        }catch(error){setMapError(`The vector style could not be prepared: ${error.message}`)}
      })
      map.on('error',()=>{if(!map.isStyleLoaded())setMapError('The map style could not be loaded. Check your internet connection and reload the page.')})
    }catch(error){setMapError(`MapLibre could not start: ${error.message}`)}
    const resizeObserver=new ResizeObserver(()=>map?.resize())
    resizeObserver.observe(containerRef.current)
    return()=>{resizeObserver.disconnect();markersRef.current.forEach(marker=>marker.remove());markersRef.current=[];map?.remove();mapRef.current=null}
  },[locations.length>0])

  useEffect(()=>{
    if(!mapReady||!mapRef.current)return
    markersRef.current.forEach(marker=>marker.remove())
    markersRef.current=locations.map(location=>{
      const element=document.createElement('button')
      element.type='button';element.className='trip-city-marker';element.setAttribute('aria-label',`Focus ${location.name}`);element.title=`${location.name} · ${location.address}`
      const icon=document.createElement('span');icon.className='trip-city-marker-icon';icon.textContent='⚡';element.append(icon)
      element.addEventListener('click',()=>setSelected(location.bookings[0]))
      const marker=new maplibregl.Marker({element,anchor:'bottom'}).setLngLat(location.point).addTo(mapRef.current)
      marker.tripPoint=location.point
      return marker
    })
  },[mapReady,locations,setSelected])

  useEffect(()=>{
    if(!mapReady||!mapRef.current)return
    markersRef.current.forEach(marker=>{const point=coords(selected);const active=point&&marker.tripPoint[0]===point[0]&&marker.tripPoint[1]===point[1];marker.getElement().classList.toggle('selected',Boolean(active))})
    const point=coords(selected)
    if(point)mapRef.current.flyTo({center:point,zoom:15.4,pitch:58,bearing:-18,duration:1500,essential:true})
  },[mapReady,selected?.id,selected?.latitude,selected?.longitude])

  const fitAll=()=>{
    const map=mapRef.current
    if(!map||!locations.length)return
    if(locations.length===1){map.flyTo({center:locations[0].point,zoom:14,pitch:52,bearing:-12,duration:1200,essential:true});return}
    const bounds=new maplibregl.LngLatBounds();locations.forEach(location=>bounds.extend(location.point))
    map.fitBounds(bounds,{padding:{top:80,bottom:110,left:70,right:70},maxZoom:13.5,pitch:52,bearing:-12,duration:1400})
  }
  const focusBooking=()=>{if(coords(selected)&&mapRef.current)mapRef.current.flyTo({center:coords(selected),zoom:15.4,pitch:58,bearing:-18,duration:1300,essential:true});else fitAll()}
  useEffect(()=>{let live=true;async function loadChargerType(){setChargerType('');if(!selected?.port_id)return;try{const response=await fetch(`${apiBase}/stations`);if(!response.ok)return;const stations=await response.json(),station=stations.find(item=>item.name===selected.station_name&&item.address===selected.address);if(!station)return;const portResponse=await fetch(`${apiBase}/stations/${station.id}/ports`);if(!portResponse.ok)return;const ports=await portResponse.json(),port=ports.find(item=>String(item.id)===String(selected.port_id));if(live&&port?.charger_type)setChargerType(port.charger_type)}catch{/* keep booking details available if optional station lookup fails */}}loadChargerType();return()=>{live=false}},[selected?.id])
  const toggleFullscreen=async()=>{try{if(!document.fullscreenElement)await containerRef.current?.parentElement?.requestFullscreen();else await document.exitFullscreen()}catch(error){setMapError(`Fullscreen is unavailable: ${error.message}`)}}
  useEffect(()=>{const update=()=>{setFullscreen(Boolean(document.fullscreenElement));mapRef.current?.resize()};document.addEventListener('fullscreenchange',update);return()=>document.removeEventListener('fullscreenchange',update)},[])

  return <section className={`trips-map trips-city-map ${fullscreen?'trips-map-fullscreen':''}`}>
    <div className="trip-map-canvas" ref={containerRef}/>
    {!locations.length&&<div className="trip-map-empty"><MapPin size={22}/><b>No station coordinates available</b><span>Map positions require actual latitude and longitude from station records. Ask an administrator to add missing coordinates.</span></div>}
    <div className="trips-map-label"><span className="scene-live-dot"/> 3D CITY MAP <span>·</span> {selected?.station_name||'BOOKED STATIONS'}</div>
    <div className="trip-city-actions"><button type="button" onClick={fitAll} title="Show all booked stations"><MapPin size={14}/><span>All stations</span></button><button type="button" onClick={focusBooking} title="Focus selected station or reset the map"><RotateCcw size={14}/><span>Reset view</span></button><button type="button" onClick={toggleFullscreen} title="Fullscreen"><Expand size={14}/><span>Fullscreen</span></button></div>
    {bookings.length>validBookings.length&&<div className="trip-map-missing">{bookings.length-validBookings.length} booking{bookings.length-validBookings.length===1?'':'s'} missing valid station coordinates. Ask an administrator to add the exact coordinates.</div>}
    {mapError&&<div className="trip-map-error">{mapError}</div>}
    {selected&&<div className="trip-map-card"><div className="trip-map-card-head"><span className="trip-map-icon"><Zap size={16}/></span><div><span>SELECTED BOOKING · #{selected.id}</span><b>{selected.station_name}</b></div><span className={`scene-booking-status ${String(selected.status).toLowerCase()}`}>{selected.status}</span></div><small><MapPin size={12}/>{selected.address}</small><div className="trip-map-card-facts"><span><CalendarDays size={12}/>{formatDate(selected.start_time)}</span><span><CarFront size={12}/>{chargerType||'Charger type unavailable'} · {selected.connector_type}</span></div><div className="trip-map-card-facts"><span><BatteryCharging size={12}/>{Number(selected.energy_kwh).toLocaleString()} kWh</span><strong>₹{Number(selected.total_cost).toFixed(2)}</strong></div><div className="trip-map-coordinate">{coords(selected)?`LOCATION ${coords(selected)[1].toFixed(5)}, ${coords(selected)[0].toFixed(5)}`:'Station coordinates unavailable'}</div></div>}
    <div className="scene-help"><CircleHelp size={13}/> Drag to rotate · Scroll to zoom · Right-drag to tilt</div>
  </section>
}

function TripCard({booking,active,onSelect}) {
  const done=booking.status==='COMPLETED'
  return <button type="button" onClick={onSelect} className={`trip-card trip-card-selectable ${active?'trip-card-active':''}`}><div className="trip-card-top"><span className={`status-pill ${String(booking.status).toLowerCase()}`}>{done?'CHARGED':booking.status==='CANCELLED'?'CANCELLED':upcoming(booking)?'UPCOMING':'CONFIRMED'}</span><span className="trip-number">#{booking.id}</span></div><h3>{booking.station_name}</h3><p className="trip-address"><MapPin size={13}/>{booking.address}</p><div className="trip-date"><CalendarDays size={14}/><span>{formatDate(booking.start_time)}</span></div><div className="trip-details"><span><Zap size={13}/>{booking.port_code} · {booking.connector_type}</span><span><BatteryCharging size={13}/>{Number(booking.energy_kwh).toLocaleString()} kWh</span></div><div className="trip-card-bottom"><b>₹{Number(booking.total_cost).toFixed(2)}</b><span>Focus on map <ArrowRight size={13}/></span></div></button>
}

export default function TripsPage(){
  const [bookings,setBookings]=useState([]),[filter,setFilter]=useState('ALL'),[error,setError]=useState(''),[loading,setLoading]=useState(true),[selected,setSelected]=useState(null)
  useEffect(()=>{const token=localStorage.getItem('smart-ev-token');if(!token){setError('Sign in to see charging trips associated with your account.');setLoading(false);return}fetch(`${apiBase}/bookings/mine`,{headers:{Authorization:`Bearer ${token}`}}).then(async response=>{const body=await response.json().catch(()=>({}));if(!response.ok)throw Error(body.message||'Could not load your charging bookings.');return body}).then(data=>{setBookings(data);setSelected(data.find(b=>b.status!=='CANCELLED'&&coords(b))||data[0]||null)}).catch(err=>setError(err instanceof TypeError?'Cannot reach Smart EV. Check that the backend is running.':err.message)).finally(()=>setLoading(false))},[])
  const filtered=useMemo(()=>bookings.filter(item=>filter==='ALL'||(filter==='UPCOMING'?upcoming(item):!upcoming(item))),[bookings,filter])
  const delivered=bookings.filter(item=>item.status==='COMPLETED').reduce((sum,item)=>sum+Number(item.energy_kwh||0),0)
  return <><div className="trips-title-row"><div><div className="eyebrow"><i/> YOUR CHARGING ACTIVITY</div><h1>My trips</h1><p>See where your charging bookings take you and what’s coming up.</p></div><Link className="button primary" to="/app/stations"><MapPin size={15}/> Plan a charging stop</Link></div><div className="trip-summary"><div><span>TOTAL TRIPS</span><b>{bookings.length}</b></div><div><span>BOOKED STOPS</span><b>{new Set(bookings.filter(b=>b.status!=='CANCELLED').map(b=>b.station_name)).size}</b></div><div><span>COMPLETED ENERGY</span><b>{delivered.toLocaleString()} kWh</b></div><div className="trip-summary-note"><Leaf size={17}/><span>Drive clean. A greener tomorrow starts with every booked charge.</span></div></div>{error&&<div className="notice">{error}{!localStorage.getItem('smart-ev-token')&&<> <Link to="/login">Sign in</Link></>}</div>}{loading?<div className="empty-panel"><div className="empty-icon"><Route size={21}/></div><b>Loading your charging activity…</b></div>:bookings.length>0?<div className="trips-layout"><TripsMap bookings={bookings} selected={selected} setSelected={setSelected}/><section className="trip-list"><div className="trip-list-head"><div><span className="eyebrow">YOUR TRIPS</span><h2>Charging itinerary</h2></div><label className="trip-filter"><select aria-label="Filter charging stops" value={filter} onChange={event=>setFilter(event.target.value)}><option value="ALL">All bookings</option><option value="UPCOMING">Upcoming</option><option value="PAST">Past and cancelled</option></select><ChevronDown size={13}/></label></div>{filtered.length?filtered.map(booking=><TripCard key={booking.id} booking={booking} active={String(selected?.id)===String(booking.id)} onSelect={()=>setSelected(booking)}/>):<div className="empty-panel trip-filter-empty"><b>No {filter==='UPCOMING'?'upcoming':'past'} stops</b><span>Choose another filter or plan a charging stop.</span></div>}</section></div>:!error&&<div className="empty-panel trips-empty"><div className="empty-icon"><Route size={22}/></div><b>No charging trips yet</b><span>Your confirmed bookings will appear here as charging stops on the map.</span><Link className="button secondary" to="/app/stations">Find a charging station <ArrowRight size={15}/></Link></div>}</>
}
