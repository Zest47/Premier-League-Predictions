import { useEffect, useState } from 'react'
import { getMatches, getGameweeks, getMyPredictions, getMyPredictionResults, saveWeekScores, type WeekCalendar } from '../services/api'
import type { Match, Prediction, PredictionResult } from '../types/api'
import GameweekSelector from './GameweekSelector'
import { Link } from 'react-router-dom'
import { useAuth } from '../context/useAuth'

type Draft = {home: string; away: string}

export default function WeekEditor({mode}: {mode: 'admin' | 'predictions' | 'matches'}) {
  const {user} = useAuth()
  const admin = mode === 'admin', readonly = mode === 'matches'
  const allowed = readonly || (admin ? user?.role === 'ADMIN' : !!user)
  const [matches,setMatches] = useState<Match[]>([])
  const [calendar,setCalendar] = useState<WeekCalendar | null>(null)
  const [predictions,setPredictions] = useState<Prediction[]>([])
  const [results,setResults] = useState<PredictionResult[]>([])
  const [selected,setSelected] = useState<number | null>(null)
  const [drafts,setDrafts] = useState<Record<number,Draft>>({})
  const [error,setError] = useState(''), [success,setSuccess] = useState('')
  const [saving,setSaving] = useState(false), [attempt,setAttempt] = useState(0)
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    const timer = window.setInterval(() => {
      setNow(Date.now())
    }, 1000)

    return () => window.clearInterval(timer)
  }, [])
  useEffect(() => {
    if (!allowed) return
    let active = true
    Promise.all([getMatches(),getGameweeks(),mode === 'predictions' ? getMyPredictions() : Promise.resolve([]),mode === 'predictions' ? getMyPredictionResults() : Promise.resolve([])]).then(([m,c,p,r]) => {
      if (!active) return
      setMatches(m);setCalendar(c);setPredictions(p);setResults(r)
    }).catch(e => {if(active) setError(String(e.message ?? e))})
    return () => {active=false}
  },[allowed,mode,attempt,user])
  const week = selected ?? calendar?.currentGameweek ?? null
  const info = calendar?.weeks.find(w => w.gameweek === week)
  const locked =
  !info ||
  info.locked ||
  now >= Date.parse(info.deadline)
  const rows = matches.filter(m => m.gameweek === week).sort((a,b) => Date.parse(a.startDate)-Date.parse(b.startDate))
  function original(m: Match): Draft {
    const p = predictions.find(p => p.matchId === m.id)
    return {home: String((admin ? m.homeScore : p?.predictedHomeScore) ?? ''), away: String((admin ? m.awayScore : p?.predictedAwayScore) ?? '')}
  }
  function change(m: Match, side: keyof Draft, value: string) {
    setDrafts(old => ({...old,[m.id]: {...(old[m.id] ?? original(m)),[side]:value}}))
  }
  function select(w: number) { if (Object.keys(drafts).length && !window.confirm('Abandonner les modifications non enregistrées ?')) return; setDrafts({});setSelected(w);setError('');setSuccess('') }
  async function save() {
    if (week === null || saving) return
    const scores = rows.flatMap(m => {const d = drafts[m.id], o = original(m); return d && (d.home !== o.home || d.away !== o.away) ? [{matchId:m.id,homeScore:Number(d.home),awayScore:Number(d.away),valid:/^\d+$/.test(d.home)&&/^\d+$/.test(d.away)}] : []})
    if (!scores.length) return
    if (scores.some(s => !s.valid || s.homeScore>30 || s.awayScore>30)) {setError('Saisissez deux scores entiers entre 0 et 30 pour chaque match modifié.');return}
    if (admin && !window.confirm('Confirmer les résultats ? Les points et le classement seront recalculés.')) return
    setSaving(true);setError('');setSuccess('')
    try {await saveWeekScores(week,scores.map(({matchId,homeScore,awayScore})=>({matchId,homeScore,awayScore})),admin);setDrafts({});setSuccess('Enregistrement réussi.');setAttempt(a=>a+1)} catch(e) {setError(e instanceof Error ? e.message : 'Enregistrement impossible.')} finally {setSaving(false)}
  }
  if (!allowed) return <p>{admin ? 'Accès réservé aux administrateurs.' : <Link to="/login" className="text-lime-400">Connectez-vous pour pronostiquer.</Link>}</p>
  return <div className="space-y-3"><h1 className="text-2xl font-black">{admin ? 'Administration des résultats' : readonly ? 'Matchs' : 'Mes pronostics'}</h1>
    {error && <p role="alert" className="text-red-300">{error} <button onClick={()=>{setError('');setAttempt(a=>a+1)}}>Actualiser</button></p>}{success && <p role="status" className="text-lime-400">{success}</p>}
    {!calendar && !error && <p>Chargement…</p>}{calendar && <GameweekSelector calendar={calendar} selected={week} onSelect={select} disabled={saving}/>}
    {mode === 'predictions' && info && <p className="text-sm text-gray-400">{locked ? 'Journée verrouillée' : `Date limite : ${new Date(info.deadline).toLocaleString('fr-BE')}`} · {rows.reduce((sum,m)=>sum+(results.find(r=>r.matchId===m.id)?.points??0),0)} pts</p>}
    <div className="space-y-1">{rows.map(m=>{const d=drafts[m.id]??original(m), points=results.find(r=>r.matchId===m.id)?.points, editable=!readonly && (admin ? Date.parse(m.startDate) <= now && ['SCHEDULED','LIVE','FINISHED'].includes(m.status) : !locked && m.status === 'SCHEDULED');return <div key={m.id} className="grid grid-cols-[minmax(0,1fr)_auto] items-center gap-2 rounded-lg bg-[#19232e] px-3 py-2 sm:grid-cols-[minmax(0,1fr)_auto_minmax(0,1fr)_auto]">
      <span className="text-sm font-semibold">{m.homeTeam.name}</span><div className="flex items-center gap-1">{editable ? (['home','away'] as const).map(side=><input key={side} aria-label={`${side==='home'?m.homeTeam.name:m.awayTeam.name} — score`} type="number" min="0" max="30" step="1" value={d[side]} disabled={saving} onChange={e=>change(m,side,e.target.value)} className="w-12 rounded bg-[#0c1118] p-1 text-center"/>) : <span className="tabular-nums">{readonly ? `${m.homeScore??'—'} : ${m.awayScore??'—'}` : `${d.home||'—'} : ${d.away||'—'}`}</span>}</div><span className="text-sm font-semibold sm:text-right">{m.awayTeam.name}</span><div className="flex items-center justify-end gap-2 text-xs text-gray-400">{mode==='predictions' && <><span>Réel : {m.homeScore??'—'}–{m.awayScore??'—'}</span><span className={`flex h-7 w-7 items-center justify-center rounded-full font-bold text-white ${points===3?'bg-green-700':points===1?'bg-orange-700':points===0?'bg-red-700':'bg-gray-700'}`}>{points??'—'}</span></>}{mode!=='predictions' && <span>{m.status==='FINISHED'?'Terminé':new Date(m.startDate).toLocaleString('fr-BE',{dateStyle:'short',timeStyle:'short'})}</span>}</div></div>})}</div>
    {!readonly && <button type="button" disabled={
  saving ||
  !Object.keys(drafts).length ||
  (mode === 'predictions' && locked)
} onClick={save} className="w-full rounded-lg bg-lime-400 p-2 font-bold text-black disabled:opacity-40">{saving?'Enregistrement…':'Tout enregistrer'}</button>}
  </div>
}
