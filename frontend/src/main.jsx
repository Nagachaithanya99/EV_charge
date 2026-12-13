import React from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import App from './App.jsx'
import './styles.css'

const savedTheme = localStorage.getItem('smart-ev-theme-v2') || 'light'
document.documentElement.dataset.theme = savedTheme
localStorage.setItem('smart-ev-theme-v2', savedTheme)

createRoot(document.getElementById('root')).render(<React.StrictMode><BrowserRouter><App /></BrowserRouter></React.StrictMode>)
