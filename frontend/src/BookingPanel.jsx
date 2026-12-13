import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowRight, MapPin } from 'lucide-react'

const apiBase = import.meta.env.VITE_API_URL || 'http://localhost:8080/api'
const durationOptions = [60, 90, 120, 180, 240, 360, 480]
const pad = (value) => String(value).padStart(2, '0')
const localDate = (date) => `${date.getFullYear()}-${pad(date.getMonth()+1)}-${pad(date.getDate())}`
const localTime = (date) => `${pad(date.getHours())}:${pad(date.getMinutes())}`
function initialStart(){const date=new Date();date.setMinutes(Math.ceil((date.getMinutes()+10)/15)*15,0,0);return date}

function estimateMinutes(port, energy) {
  if (!port || !Number.isFinite(Number(energy)) || Number(energy) <= 0 || Number(port.power_kw) <= 0) return 0
  const kwh = Number(energy), power = Number(port.power_kw)
  if (port.charger_type === 'DC') {
    const efficientPower = power * 0.92
    return Math.ceil((((0.8*kwh)/efficientPower)+((0.2*kwh)/(efficientPower*0.5)))*60+3)
  }
  return Math.ceil(kwh/(power*0.9)*60)
}

function estimateCost(port, energy, time) {
  if (!port || !Number.isFinite(Number(energy)) || Number(energy) <= 0) return 0
  const peak = Number(time.split(':')[0]) >= 18 && Number(time.split(':')[0]) < 22
  const multiplier = peak ? (port.charger_type === 'DC' ? 1.4 : 1.25) : 1
  const subtotal = Number(energy)*Number(port.base_rate_per_kwh)*multiplier + (port.charger_type === 'DC' ? 15 : 0)
  return Math.round(subtotal*1.18*100)/100
}

function formatDuration(minutes) {
  if (!minutes) return '—'
  const h=Math.floor(minutes/60),m=minutes%60
  return [h?`${h} hr${h===1?'':'s'}`:'',m?`${m} min`:''].filter(Boolean).join(' ')
}
function localStamp(value){return `${localDate(value)}T${localTime(value)}:${pad(value.getSeconds())}`}

export default function BookingPanel({ station, ports, requestedConnector, onClose }) {
  const available = ports.filter(port => port.status === 'AVAILABLE')
  const firstConnector = requestedConnector || available[0]?.connector_type || ''
  const [connector,setConnector]=useState(firstConnector)
  const matching=available.filter(port=>!connector||port.connector_type===connector)
  const [portId,setPortId]=useState(String(matching[0]?.id||''))
  const [energy,setEnergy]=useState('20')
  const [duration,setDuration]=useState(90)
  const [startDefault]=useState(initialStart)
  const [date,setDate]=useState(()=>localDate(startDefault))
  const [time,setTime]=useState(()=>localTime(startDefault))
  const [message,setMessage]=useState('')
  const [busy,setBusy]=useState(false)
  const [bookedWindows,setBookedWindows]=useState([])
  const [availabilityLoading,setAvailabilityLoading]=useState(false)
  const [availabilityError,setAvailabilityError]=useState('')
  const [availabilityRefresh,setAvailabilityRefresh]=useState(0)
  const port=useMemo(()=>matching.find(item=>String(item.id)===portId)||matching[0],[matching,portId])
  const requiredMinutes=estimateMinutes(port,energy)
  const suggestedDuration=durationOptions.find(option=>option>=requiredMinutes)
  const durationInvalid=requiredMinutes>0&&(!suggestedDuration||duration<requiredMinutes)
  const cost=estimateCost(port,energy,time)
  const startAt=date&&time?new Date(`${date}T${time}:00`):null
  const endAt=startAt?new Date(startAt.getTime()+duration*60000):null
  const startStamp=startAt?localStamp(startAt):''
  const endStamp=endAt?localStamp(endAt):''
  const conflictingWindow=bookedWindows.find(window=>startStamp<window.endTime&&endStamp>window.startTime)
  const startIsPast=!startAt||Number.isNaN(startAt.getTime())||startAt<=new Date()

  useEffect(()=>{
    if(!port||!date){setBookedWindows([]);return}
    const controller=new AbortController()
    setAvailabilityLoading(true);setAvailabilityError('')
    fetch(`${apiBase}/stations/${station.id}/ports/${port.id}/availability?date=${date}`,{signal:controller.signal})
      .then(async response=>{const body=await response.json().catch(()=>[]);if(!response.ok)throw Error(body.message||'Could not check port availability.');return body})
      .then(setBookedWindows)
      .catch(error=>{if(error.name!=='AbortError'){setBookedWindows([]);setAvailabilityError(error.message)}})
      .finally(()=>{if(!controller.signal.aborted)setAvailabilityLoading(false)})
    return ()=>controller.abort()
  },[station.id,port?.id,date,availabilityRefresh])

  useEffect(()=>{
    const next=available.filter(item=>!connector||item.connector_type===connector)
    if(!next.some(item=>String(item.id)===portId))setPortId(String(next[0]?.id||''))
  },[connector,ports])
  useEffect(()=>{if(suggestedDuration)setDuration(suggestedDuration)},[portId,energy,ports])

  async function submit(event) {
    event.preventDefault()
    setMessage('')
    if(!localStorage.getItem('smart-ev-token')){setMessage('Please sign in before booking.');return}
    if(!port){setMessage('Choose an available port that matches your vehicle connector.');return}
    if(requiredMinutes>480){setMessage('This energy amount needs more than the 8-hour booking limit on this port. Choose a faster port or lower the energy amount.');return}
    if(durationInvalid){setMessage(`This charge needs about ${formatDuration(requiredMinutes)}. Choose at least ${formatDuration(suggestedDuration)}.`);return}
    if(startIsPast){setMessage('Choose a start time in the future.');return}
    if(availabilityLoading){setMessage('Checking this port’s schedule. Please wait a moment.');return}
    if(conflictingWindow){setMessage(`This port is booked from ${conflictingWindow.startTime.slice(11,16)} to ${conflictingWindow.endTime.slice(11,16)}. Choose another time or port.`);return}
    setBusy(true)
    try {
      const response=await fetch(`${apiBase}/bookings`,{method:'POST',headers:{'Content-Type':'application/json',Authorization:`Bearer ${localStorage.getItem('smart-ev-token')}`},body:JSON.stringify({portId:Number(port.id),vehicleConnector:connector,startTime:startStamp,endTime:endStamp,energyKwh:Number(energy)})})
      const body=await response.json().catch(()=>({}))
      if(!response.ok){if(response.status===409){setAvailabilityRefresh(value=>value+1);throw Error('This slot was just booked by someone else. The schedule is refreshing; choose another time.')}throw Error(body.message||'We could not create that booking. Check the selected time and try again.')}
      setMessage(`Booking #${body.id} confirmed. Estimated total: ₹${Number(body.totalCost).toFixed(2)}.`)
    } catch(error) { setMessage(error instanceof TypeError?'Could not reach the booking service. Check that the backend is running.':error.message) }
    finally { setBusy(false) }
  }

  return <section className="booking-panel" aria-labelledby="booking-title">
    <div className="panel-head"><div><span className="eyebrow">RESERVE A CONNECTOR</span><h3 id="booking-title">{station.name}</h3></div><button className="icon-button" onClick={onClose} aria-label="Close booking">×</button></div>
    <p className="booking-address"><MapPin size={13}/>{station.address}</p>
    {message&&<div className={message.startsWith('Booking #')?'booking-success':'notice'} role="status">{message}{message.startsWith('Please sign in')&&<> <Link to="/login">Sign in</Link></>}</div>}
    {!available.length?<div className="booking-empty">No ports are currently available at this station. Choose another station to continue.</div>:<form className="booking-form" onSubmit={submit}>
      <label>Vehicle connector<select value={connector} onChange={event=>setConnector(event.target.value)}>{[...new Set(available.map(item=>item.connector_type))].map(value=><option key={value}>{value}</option>)}</select></label>
      <label>Available port<select required value={port?String(port.id):''} onChange={event=>setPortId(event.target.value)}>{matching.map(item=><option value={item.id} key={item.id}>{item.port_code} · {item.charger_type} · {item.power_kw} kW · ₹{item.base_rate_per_kwh}/kWh</option>)}</select></label>
      <label>Date<input required name="date" type="date" min={localDate(new Date())} value={date} onChange={event=>{setDate(event.target.value);setMessage('')}}/></label>
      <label>Start time<input required name="time" type="time" value={time} onChange={event=>{setTime(event.target.value);setMessage('')}}/></label>
      <label>Duration<select value={duration} onChange={event=>setDuration(Number(event.target.value))}>{durationOptions.map(value=><option key={value} value={value}>{formatDuration(value)}{suggestedDuration===value?' · recommended':''}</option>)}</select></label>
      <label>Energy required<input required type="number" min="1" max="200" step="0.5" value={energy} onChange={event=>setEnergy(event.target.value)}/></label>
      <div className={`charge-estimate ${durationInvalid||conflictingWindow||startIsPast?'estimate-warning':''}`}><span>{requiredMinutes?`Estimated charge time: ${formatDuration(requiredMinutes)}`:'Enter energy to estimate charge time'}</span><b>{port&&energy?`Estimated total ₹${cost.toFixed(2)}`:''}</b>{durationInvalid&&<small>{requiredMinutes>480?'Over the 8-hour booking limit.':'Increase duration to meet the estimated charge time.'}</small>}{startIsPast&&<small>Choose a future start time.</small>}{availabilityLoading&&<small>Checking this port’s schedule…</small>}{conflictingWindow&&<small>Booked {conflictingWindow.startTime.slice(11,16)}–{conflictingWindow.endTime.slice(11,16)}. <button type="button" className="next-slot-button" onClick={()=>{const next=new Date(conflictingWindow.endTime);next.setMinutes(Math.ceil(next.getMinutes()/15)*15,0,0);setDate(localDate(next));setTime(localTime(next));setMessage('')}}>Try {conflictingWindow.endTime.slice(11,16)}</button></small>}{availabilityError&&<small>{availabilityError} The server will recheck before confirming.</small>}</div>
      <button className="button primary" disabled={busy||!port||durationInvalid||startIsPast||availabilityLoading||Boolean(conflictingWindow)}>{busy?'Confirming…':'Confirm booking'} <ArrowRight size={15}/></button>
    </form>}
  </section>
}
