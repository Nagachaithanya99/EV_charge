import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { ArrowRight, Eye, EyeOff, Zap } from 'lucide-react'

const apiBase = import.meta.env.VITE_API_URL || 'http://localhost:8080/api'

export default function Auth({ register = false }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [visible, setVisible] = useState(false)
  const navigate = useNavigate()
  const routeState = useLocation()

  async function submit(event) {
    event.preventDefault()
    setError('')
    const form = event.currentTarget
    const values = Object.fromEntries(new FormData(form))

    if (register) {
      const username = values.username?.trim() || ''
      const legacyUsername = /^[A-Za-z0-9_.]{3,30}$/.test(username)
      const emailUsername = username.length <= 50 && /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/.test(username)
      if (!values.fullName?.trim()) return setError('Enter your full name to create an account.')
      if (!legacyUsername && !emailUsername) return setError('Use a username with 3–30 letters, numbers, dots or underscores, or enter an email address up to 50 characters.')
      if ((values.password || '').length < 6) return setError('Choose a password with at least 6 characters.')
      if (values.password !== values.confirmPassword) return setError('Those passwords do not match. Check them and try again.')
      delete values.confirmPassword
      values.username = username
      values.fullName = values.fullName.trim()
    }

    setBusy(true)
    try {
      const response = await fetch(`${apiBase}/auth/${register ? 'register' : 'login'}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(values),
      })
      const body = await response.json().catch(() => ({}))
      if (!response.ok) throw new Error(body.message || 'Please check your details and try again.')

      if (register) {
        navigate('/login', { state: { registered: true } })
        return
      }
      localStorage.setItem('smart-ev-token', body.token)
      localStorage.setItem('smart-ev-user', JSON.stringify(body.user))
      navigate(body.user.role === 'ADMIN' ? '/admin' : '/app', { replace: true })
    } catch (cause) {
      setError(cause instanceof TypeError
        ? 'Smart EV could not reach the backend. Make sure the backend is running, then try again.'
        : cause.message)
    } finally {
      setBusy(false)
    }
  }

  const loginNotice = !register && routeState.state?.registered

  return <div className="auth-page">
    <Link className="brand" to="/" aria-label="Smart EV home">
      <span className="brand-mark"><Zap size={20}/></span>
      <span>SMART<span className="brand-light">EV</span><small>CHARGING NETWORK</small></span>
    </Link>
    <form className="auth-card" onSubmit={submit} noValidate>
      <div className="eyebrow">{register ? 'WELCOME ABOARD' : 'WELCOME BACK'}</div>
      <h1>{register ? 'Create your account' : 'Sign in to Smart EV'}</h1>
      <p>{register ? 'Create an account to find stations and manage bookings.' : 'Sign in to see your bookings and charging network.'}</p>
      {loginNotice && <div className="auth-success" role="status">Your account is ready. Sign in to continue.</div>}
      {register && <label>Full name<input required name="fullName" autoComplete="name" placeholder="Your full name" maxLength={100}/></label>}
      <label>Username or email<input required name="username" autoComplete="username" placeholder={register ? 'e.g. driver_01 or name@example.com' : 'Enter your username or email'} maxLength={50}/>{register && <small className="field-hint">Use 3–30 letters, numbers, dots or underscores, or an email address.</small>}</label>
      <label>Password<div className="password-control"><input required name="password" type={visible ? 'text' : 'password'} minLength={6} autoComplete={register ? 'new-password' : 'current-password'} placeholder={register ? 'At least 6 characters' : 'Enter your password'}/><button className="password-toggle" type="button" onClick={()=>setVisible(!visible)} aria-label={visible ? 'Hide password' : 'Show password'} title={visible ? 'Hide password' : 'Show password'}>{visible ? <EyeOff size={17}/> : <Eye size={17}/>}</button></div></label>
      {register && <label>Confirm password<div className="password-control"><input required name="confirmPassword" type={visible ? 'text' : 'password'} autoComplete="new-password" placeholder="Enter your password again"/><button className="password-toggle" type="button" onClick={()=>setVisible(!visible)} aria-label={visible ? 'Hide password' : 'Show password'} title={visible ? 'Hide password' : 'Show password'}>{visible ? <EyeOff size={17}/> : <Eye size={17}/>}</button></div></label>}
      {!register && <label>Account type<select name="role"><option value="USER">Driver</option><option value="ADMIN">Administrator</option></select></label>}
      {error && <div className="auth-error" role="alert">{error}</div>}
      <button className="button primary full-width auth-submit" disabled={busy}>{busy ? 'Please wait…' : register ? 'Create account' : 'Sign in'} <ArrowRight size={15}/></button>
      <div className="auth-switch">{register ? 'Already have an account?' : 'New to Smart EV?'} <Link to={register ? '/login' : '/register'}>{register ? 'Sign in' : 'Create an account'}</Link></div>
    </form>
    <span className="auth-foot">SMART EV NETWORK · SECURE ACCOUNT ACCESS</span>
  </div>
}
