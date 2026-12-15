/* ═══════════════════════════════════════════════════════════════
   DOCTEUR X — sidebar.js
   Socle commun : icônes, session, navigation par rôle et statut,
   barre du haut, centre de notifications en temps réel, toasts.
═══════════════════════════════════════════════════════════════ */

/* ── Configuration de la plateforme ─────────────────────────── */
const DX_CONFIG = {
  appName: 'Docteur X',
  tagline: 'Santé numérique',
  // ⚠️ Remplacez par le vrai numéro du centre d'assistance avant l'ouverture au public.
  emergencyDisplay: '0800 DX SANTE',
  emergencyTel: 'tel:+243000000000',
  version: '4.5.0',
  year: 2026,
};

/* ── Icônes (style trait 24×24) ─────────────────────────────── */
const ICONS = {
  cross: '<path d="M12 4v16M4 12h16"/>',
  home: '<path d="M3 10.5 12 3l9 7.5"/><path d="M5 9.5V20a1 1 0 0 0 1 1h4v-6h4v6h4a1 1 0 0 0 1-1V9.5"/>',
  stethoscope: '<path d="M11 2v2"/><path d="M5 2v2"/><path d="M5 3H4a2 2 0 0 0-2 2v4a6 6 0 0 0 12 0V5a2 2 0 0 0-2-2h-1"/><path d="M8 15a6 6 0 0 0 12 0v-3"/><circle cx="20" cy="10" r="2"/>',
  pill: '<path d="m10.5 20.5 10-10a4.95 4.95 0 1 0-7-7l-10 10a4.95 4.95 0 1 0 7 7Z"/><path d="m8.5 8.5 7 7"/>',
  siren: '<path d="M7 18v-6a5 5 0 1 1 10 0v6"/><path d="M5 21a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-1a2 2 0 0 0-2-2H7a2 2 0 0 0-2 2z"/><path d="M21 12h1"/><path d="M18.5 4.5 18 5"/><path d="M2 12h1"/><path d="M12 2v1"/><path d="m4.9 4.9.7.7"/><path d="M12 12v6"/>',
  video: '<path d="m16 13 5.2 3.5a.5.5 0 0 0 .8-.4V7.9a.5.5 0 0 0-.8-.4L16 10.5"/><rect x="2" y="6" width="14" height="12" rx="2"/>',
  message: '<path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/>',
  dashboard: '<rect x="3" y="3" width="7" height="9" rx="1.5"/><rect x="14" y="3" width="7" height="5" rx="1.5"/><rect x="14" y="12" width="7" height="9" rx="1.5"/><rect x="3" y="16" width="7" height="5" rx="1.5"/>',
  logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4"/><path d="m16 17 5-5-5-5"/><path d="M21 12H9"/>',
  user: '<path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>',
  users: '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/>',
  calendar: '<rect x="3" y="4" width="18" height="18" rx="2"/><path d="M16 2v4M8 2v4M3 10h18"/>',
  bell: '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/>',
  search: '<circle cx="11" cy="11" r="7.5"/><path d="m21 21-4.3-4.3"/>',
  phone: '<path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.57 2.81.7A2 2 0 0 1 22 16.92z"/>',
  check: '<path d="M20 6 9 17l-5-5"/>',
  'check-circle': '<circle cx="12" cy="12" r="10"/><path d="m9 12 2 2 4-4"/>',
  x: '<path d="M18 6 6 18M6 6l12 12"/>',
  edit: '<path d="M17 3a2.85 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z"/><path d="m15 5 4 4"/>',
  'chevron-right': '<path d="m9 18 6-6-6-6"/>',
  'chevron-left': '<path d="m15 18-6-6 6-6"/>',
  'arrow-right': '<path d="M5 12h14M12 5l7 7-7 7"/>',
  'arrow-left': '<path d="M19 12H5M12 19l-7-7 7-7"/>',
  star: '<path d="M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01z"/>',
  truck: '<path d="M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2"/><path d="M15 18H9"/><path d="M19 18h2a1 1 0 0 0 1-1v-3.65a1 1 0 0 0-.22-.62l-3.48-4.35A1 1 0 0 0 17.52 8H14"/><circle cx="17" cy="18" r="2"/><circle cx="7" cy="18" r="2"/>',
  store: '<path d="M4 10v10h16V10"/><path d="M2.5 7 4.5 3h15l2 4"/><path d="M2.5 7h19v1.5a3 3 0 0 1-4.75 2.4 3 3 0 0 1-4.75 0 3 3 0 0 1-4.75 0A3 3 0 0 1 2.5 8.5Z"/><path d="M10 20v-5h4v5"/>',
  clock: '<circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/>',
  shield: '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/>',
  heart: '<path d="M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"/>',
  'heart-pulse': '<path d="M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z"/><path d="M3.22 12H9.5l.5-1 2 4.5 2-7 1.5 3.5h5.27"/>',
  baby: '<path d="M9 12h.01M15 12h.01"/><path d="M10 16c.5.3 1.2.5 2 .5s1.5-.2 2-.5"/><path d="M19 6.3a9 9 0 0 1 1.8 3.9 2 2 0 0 1 0 3.6 9 9 0 0 1-17.6 0 2 2 0 0 1 0-3.6A9 9 0 0 1 12 3c2 0 3.5 1.1 3.5 2.5s-.9 2.5-2 2.5c-.8 0-1.5-.4-1.5-1"/>',
  brain: '<path d="M12 5a3 3 0 1 0-5.997.125 4 4 0 0 0-2.526 5.77 4 4 0 0 0 .556 6.588A4 4 0 1 0 12 18Z"/><path d="M12 5a3 3 0 1 1 5.997.125 4 4 0 0 1 2.526 5.77 4 4 0 0 1-.556 6.588A4 4 0 1 1 12 18Z"/><path d="M12 5v13"/>',
  eye: '<path d="M2 12s3-7 10-7 10 7 10 7-3 7-10 7-10-7-10-7Z"/><circle cx="12" cy="12" r="3"/>',
  'eye-off': '<path d="M10.7 5.08A10.7 10.7 0 0 1 22 12a10.8 10.8 0 0 1-1.44 2.49"/><path d="M14.08 14.16a3 3 0 0 1-4.24-4.24"/><path d="M17.48 17.5A10.75 10.75 0 0 1 2 12a10.75 10.75 0 0 1 4.45-5.14"/><path d="m2 2 20 20"/>',
  ear: '<path d="M6 8.5a6.5 6.5 0 1 1 13 0c0 6-6 6-6 10a3.5 3.5 0 1 1-7 0"/><path d="M15 8.5a2.5 2.5 0 0 0-5 0v1a2 2 0 1 1 0 4"/>',
  microscope: '<path d="M6 18h8M3 22h18"/><path d="M14 22a7 7 0 1 0 0-14h-1"/><path d="M9 14h2"/><path d="M9 12a2 2 0 0 1-2-2V6h6v4a2 2 0 0 1-2 2Z"/><path d="M12 6V3a1 1 0 0 0-1-1H9a1 1 0 0 0-1 1v3"/>',
  venus: '<circle cx="12" cy="9" r="6"/><path d="M12 15v7M9 19h6"/>',
  activity: '<path d="M22 12h-4l-3 9L9 3l-3 9H2"/>',
  file: '<path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z"/><path d="M14 2v4a2 2 0 0 0 2 2h4"/><path d="M16 13H8M16 17H8M10 9H8"/>',
  send: '<path d="M14.54 21.69a.5.5 0 0 0 .94-.02l6.5-19a.5.5 0 0 0-.64-.64l-19 6.5a.5.5 0 0 0-.02.94l7.93 3.18a2 2 0 0 1 1.11 1.11z"/><path d="m21.85 2.15-10.94 10.94"/>',
  menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
  plus: '<path d="M12 5v14M5 12h14"/>',
  minus: '<path d="M5 12h14"/>',
  lock: '<rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>',
  mail: '<rect x="2" y="4" width="20" height="16" rx="2"/><path d="m22 7-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"/>',
  alert: '<path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 21h16a2 2 0 0 0 1.73-3"/><path d="M12 9v4M12 17h.01"/>',
  thermometer: '<path d="M14 4v10.54a4 4 0 1 1-4 0V4a2 2 0 0 1 4 0Z"/>',
  info: '<circle cx="12" cy="12" r="10"/><path d="M12 16v-4M12 8h.01"/>',
  ambulance: '<path d="M10 10H6M8 8v4"/><path d="M14 18V6a2 2 0 0 0-2-2H4a2 2 0 0 0-2 2v11a1 1 0 0 0 1 1h2"/><path d="M19 18h2a1 1 0 0 0 1-1v-3.28a1 1 0 0 0-.68-.95l-1.92-.64a1 1 0 0 1-.58-.5l-1.54-3.08A1 1 0 0 0 16.38 8H14"/><path d="M8 18h8"/><circle cx="17" cy="18" r="2"/><circle cx="7" cy="18" r="2"/>',
  wind: '<path d="M12.8 19.6A2 2 0 1 0 14 16H2"/><path d="M17.5 8a2.5 2.5 0 1 1 2 4H2"/><path d="M9.8 4.4A2 2 0 1 1 11 8H2"/>',
  frown: '<circle cx="12" cy="12" r="10"/><path d="M16 16s-1.5-2-4-2-4 2-4 2M9 9h.01M15 9h.01"/>',
  smile: '<circle cx="12" cy="12" r="10"/><path d="M8 14s1.5 2 4 2 4-2 4-2M9 9h.01M15 9h.01"/>',
  meh: '<circle cx="12" cy="12" r="10"/><path d="M8 15h8M9 9h.01M15 9h.01"/>',
  battery: '<rect x="2" y="7" width="16" height="10" rx="2"/><path d="M22 11v2M6 11v2"/>',
  zap: '<path d="M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14z"/>',
  car: '<path d="M19 17h2c.6 0 1-.4 1-1v-3c0-.9-.7-1.7-1.5-1.9C18.7 10.6 16 10 16 10s-1.3-1.4-2.2-2.3c-.5-.4-1.1-.7-1.8-.7H5c-.6 0-1.1.4-1.4.9l-1.4 2.9A3.7 3.7 0 0 0 2 12v4c0 .6.4 1 1 1h2"/><circle cx="7" cy="17" r="2"/><path d="M9 17h6"/><circle cx="17" cy="17" r="2"/>',
  flask: '<path d="M10 2v7.31M14 9.3V2M8.5 2h7"/><path d="M14 9.3a6.5 6.5 0 1 1-4 0"/><path d="M5.52 16h12.96"/>',
  'map-pin': '<path d="M20 10c0 5-5.54 10.19-7.4 11.8a1 1 0 0 1-1.2 0C9.54 20.19 4 15 4 10a8 8 0 0 1 16 0"/><circle cx="12" cy="10" r="3"/>',
  trending: '<path d="M22 7 13.5 15.5 8.5 10.5 2 17"/><path d="M16 7h6v6"/>',
  clipboard: '<rect x="8" y="2" width="8" height="4" rx="1"/><path d="M16 4h2a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2h2"/><path d="M9 12h6M9 16h4"/>',
  cart: '<circle cx="8" cy="21" r="1"/><circle cx="19" cy="21" r="1"/><path d="M2.05 2.05h2l2.66 12.42a2 2 0 0 0 2 1.58h9.78a2 2 0 0 0 1.95-1.57l1.65-7.43H5.12"/>',
  mic: '<path d="M12 2a3 3 0 0 0-3 3v7a3 3 0 0 0 6 0V5a3 3 0 0 0-3-3Z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2M12 19v3"/>',
  smartphone: '<rect x="5" y="2" width="14" height="20" rx="2"/><path d="M12 18h.01"/>',
  refresh: '<path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"/><path d="M8 16H3v5"/>',
  image: '<rect x="3" y="3" width="18" height="18" rx="2"/><circle cx="9" cy="9" r="2"/><path d="m21 15-3.09-3.09a2 2 0 0 0-2.82 0L6 21"/>',
  download: '<path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4"/><path d="m7 10 5 5 5-5M12 15V3"/>',
  sparkle: '<path d="M12 3l1.9 5.8L20 11l-6.1 2.2L12 19l-1.9-5.8L4 11l6.1-2.2z"/>',
  globe: '<circle cx="12" cy="12" r="10"/><path d="M2 12h20M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z"/>',
  hospital: '<path d="M12 6v4M14 14h-4M14 18h-4M14 8h-4"/><path d="M18 12h2a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2h2"/><path d="M18 22V4a2 2 0 0 0-2-2H8a2 2 0 0 0-2 2v18"/>',
  'shield-check': '<path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m9 12 2 2 4-4"/>',
  'user-check': '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="m16 11 2 2 4-4"/>',
  'user-x': '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="m17 8 5 5M22 8l-5 5"/>',
  briefcase: '<rect x="2" y="7" width="20" height="14" rx="2"/><path d="M16 21V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v16"/>',
  graduation: '<path d="M22 10 12 5 2 10l10 5 10-5Z"/><path d="M6 12v5c3 3 9 3 12 0v-5"/>',
  languages: '<path d="m5 8 6 6M4 14l6-6 2-3M2 5h12M7 2h1M22 22l-5-10-5 10M14 18h6"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 0 1-4 0v-.09A1.65 1.65 0 0 0 9 19.4a1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06A1.65 1.65 0 0 0 4.68 15a1.65 1.65 0 0 0-1.51-1H3a2 2 0 0 1 0-4h.09A1.65 1.65 0 0 0 4.6 9a1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06A1.65 1.65 0 0 0 9 4.68a1.65 1.65 0 0 0 1-1.51V3a2 2 0 0 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06A1.65 1.65 0 0 0 19.4 9a1.65 1.65 0 0 0 1.51 1H21a2 2 0 0 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/>',
  'check-double': '<path d="M18 6 7 17l-5-5"/><path d="m22 10-7.5 7.5L13 16"/>',
  camera: '<path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z"/><circle cx="12" cy="13" r="3"/>',
  navigation: '<polygon points="3 11 22 2 13 21 11 13 3 11"/>',
  inbox: '<path d="M22 12h-6l-2 3h-4l-2-3H2"/><path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z"/>',
  'bell-ring': '<path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/><path d="M4 2C2.8 3.7 2 5.7 2 8M22 8c0-2.3-.8-4.3-2-6"/>',
  'phone-missed': '<path d="m16 2 6 6M22 2l-6 6"/><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.57 2.81.7A2 2 0 0 1 22 16.92z"/>',
  'phone-off': '<path d="M10.68 13.31a16 16 0 0 0 3.41 2.6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.57 2.81.7a2 2 0 0 1 1.72 2v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.42 19.42 0 0 1-3.33-2.67m-2.67-3.34a19.79 19.79 0 0 1-3.07-8.63A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91"/><path d="M22 2 2 22"/>',
  'mic-off': '<path d="M2 2l20 20"/><path d="M18.89 13.23A7 7 0 0 0 19 12v-2M5 10v2a7 7 0 0 0 12 5"/><path d="M15 9.34V5a3 3 0 0 0-5.68-1.33"/><path d="M9 9v3a3 3 0 0 0 5.12 2.12"/><path d="M12 19v3"/>',
  'video-off': '<path d="M10.66 6H14a2 2 0 0 1 2 2v2.5l5.25-3.5a.5.5 0 0 1 .75.4v8.8"/><path d="M16 16a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h2"/><path d="m2 2 20 20"/>',
  pause: '<rect x="6" y="4" width="4" height="16" rx="1"/><rect x="14" y="4" width="4" height="16" rx="1"/>',
  key: '<circle cx="7.5" cy="15.5" r="4.5"/><path d="m10.7 12.3 9.3-9.3M17 6l3 3M15 8l2 2"/>',
  'user-plus': '<path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M19 8v6M22 11h-6"/>',
  list: '<path d="M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01"/>',
  tag: '<path d="M12.6 2.6A2 2 0 0 0 11.2 2H4a2 2 0 0 0-2 2v7.2a2 2 0 0 0 .6 1.4l8.7 8.7a2.4 2.4 0 0 0 3.4 0l6.6-6.6a2.4 2.4 0 0 0 0-3.4z"/><circle cx="7.5" cy="7.5" r=".5" fill="currentColor"/>',
  box: '<path d="M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z"/><path d="m3.3 7 8.7 5 8.7-5M12 22V12"/>',
  printer: '<path d="M6 9V2h12v7"/><path d="M6 18H4a2 2 0 0 1-2-2v-5a2 2 0 0 1 2-2h16a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-2"/><path d="M6 14h12v8H6z"/>',
  paperclip: '<path d="m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l8.57-8.57A4 4 0 1 1 18 8.84l-8.59 8.57a2 2 0 0 1-2.83-2.83l8.49-8.48"/>',
  'switch-camera': '<path d="M11 19H4a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2h5"/><path d="M13 5h7a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2h-5"/><circle cx="12" cy="12" r="3"/><path d="m18 22-3-3 3-3M6 2l3 3-3 3"/>',
  history: '<path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8"/><path d="M3 3v5h5M12 7v5l4 2"/>',
  trash: '<path d="M3 6h18M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/>',
  'landmark': '<path d="M3 22h18M6 18v-7M10 18v-7M14 18v-7M18 18v-7M12 2l9 5H3z"/>',
  radio: '<circle cx="12" cy="12" r="2"/><path d="M16.24 7.76a6 6 0 0 1 0 8.49M7.76 16.24a6 6 0 0 1 0-8.49M19.07 4.93a10 10 0 0 1 0 14.14M4.93 19.07a10 10 0 0 1 0-14.14"/>',
  headset: '<path d="M3 14v-3a9 9 0 0 1 18 0v3"/><path d="M21 15a2 2 0 0 1-2 2h-1v-6h1a2 2 0 0 1 2 2zM3 15a2 2 0 0 0 2 2h1v-6H5a2 2 0 0 0-2 2z"/><path d="M18 17v1a3 3 0 0 1-3 3h-3"/>',
};

function icon(name, cls = '') {
  return `<svg class="ico ${cls}" viewBox="0 0 24 24" aria-hidden="true">${ICONS[name] || ICONS.info}</svg>`;
}

/* Remplace les <i data-icon="nom" data-cls="..."></i> présents dans le HTML statique */
function hydrateIcons(root = document) {
  root.querySelectorAll('i[data-icon]').forEach(el => {
    el.outerHTML = icon(el.dataset.icon, el.dataset.cls || '');
  });
}

/* ── Utilitaires ────────────────────────────────────────────── */
function esc(s) {
  return String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}
function initials(name) {
  const p = String(name || '').replace(/^(Dr|Pr)\.?\s+/i, '').trim().split(/\s+/).filter(Boolean);
  if (!p.length) return 'DX';
  return ((p[0][0] || '') + (p.length > 1 ? p[p.length - 1][0] : (p[0][1] || ''))).toUpperCase();
}
function fc(n) { return new Intl.NumberFormat('fr-FR').format(n) + ' FC'; }
function nowTime() { return new Date().toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' }); }
function readJSON(key, fallback) {
  try { const v = JSON.parse(localStorage.getItem(key)); return v ?? fallback; } catch { return fallback; }
}
function writeJSON(key, val) { try { localStorage.setItem(key, JSON.stringify(val)); } catch { /* stockage indisponible */ } }

/** Date relative lisible : « à l'instant », « il y a 5 min », « hier à 14:05 », « 12 nov. à 09:30 ». */
function ago(iso) {
  if (!iso) return '';
  const d = new Date(iso), now = new Date();
  const s = Math.round((now - d) / 1000);
  const hm = d.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' });
  if (s < 45) return "à l'instant";
  if (s < 3600) return `il y a ${Math.max(1, Math.round(s / 60))} min`;
  const jour = x => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
  const ecart = Math.round((jour(now) - jour(d)) / 864e5);
  if (ecart === 0) return `il y a ${Math.round(s / 3600)} h`;
  if (ecart === 1) return `hier à ${hm}`;
  const date = d.toLocaleDateString('fr-FR', { day: 'numeric', month: 'short', year: d.getFullYear() === now.getFullYear() ? undefined : 'numeric' });
  return `${date} à ${hm}`;
}
/** Section d'une date dans une liste : Aujourd'hui, Hier, Cette semaine, Plus ancien. */
function dayGroup(iso) {
  const d = new Date(iso), now = new Date();
  const jour = x => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
  const ecart = Math.round((jour(now) - jour(d)) / 864e5);
  return ecart <= 0 ? "Aujourd'hui" : ecart === 1 ? 'Hier' : ecart < 7 ? 'Cette semaine' : 'Plus ancien';
}

/* ── Session, rôles et statut du compte ─────────────────────── */
const ROLE_LABEL = { patient: 'Patient', medecin: 'Médecin', admin: 'Administrateur', urgentiste: "Opérateur d'urgence", pharmacien: 'Pharmacien', controleur: 'Contrôleur' };
const STATUT_LABEL = { actif: 'Compte vérifié', en_attente: 'Vérification en cours', refuse: 'Demande refusée', suspendu: 'Compte suspendu' };

function getUser() { return readJSON('dx_user', null); }
function isActive(u) { return !u || (u.statut || 'actif') === 'actif'; }

/** Page d'accueil d'un utilisateur selon son rôle et le statut de son compte. */
function homeFor(u) {
  if (!u) return 'login.html';
  if (u.role === 'medecin') return isActive(u) ? 'forum.html' : 'profil.html';
  if (u.role === 'urgentiste') return 'urgences.html';
  if (u.role === 'pharmacien') return isActive(u) ? 'officine.html' : 'fiche-officine.html';
  if (u.role === 'controleur') return 'comptes.html';
  return u.role === 'admin' ? 'admin.html' : 'home.html';
}
// Compatibilité avec les pages qui lisent encore ROLE_HOME[role]
const ROLE_HOME = { patient: 'home.html', medecin: 'forum.html', admin: 'admin.html', urgentiste: 'urgences.html', pharmacien: 'officine.html', controleur: 'comptes.html' };

/* Pages accessibles par rôle ; « pro » = médecin au compte vérifié, « pharma » = pharmacien vérifié */
const PAGE_ROLES = {
  'home.html': ['patient'],
  'consultation.html': ['patient'],
  'pharmacie.html': ['patient'],
  'urgence.html': ['patient'],
  'teleconsultation.html': ['patient', 'pro'],
  'forum.html': ['pro', 'admin'],
  'urgences.html': ['pro', 'admin', 'urgentiste'],
  'utilisateurs.html': ['admin'],
  'journal.html': ['admin'],
  'compte.html': ['patient', 'medecin', 'admin', 'urgentiste', 'pharmacien', 'controleur'],
  'officine.html': ['pharma'],
  'stock.html': ['pharmacien'],
  'produits.html': ['pharmacien'],
  'pharmacie-journal.html': ['pharmacien'],
  'fiche-officine.html': ['pharmacien'],
  'profil.html': ['medecin'],
  'admin.html': ['admin'],
  'comptes.html': ['admin', 'controleur'],
  'notifications.html': ['patient', 'medecin', 'admin', 'urgentiste', 'pharmacien', 'controleur'],
};

function pageAllowed(page, u) {
  const roles = PAGE_ROLES[page];
  if (!roles) return true;
  if (roles.includes(u.role)) return true;
  if (u.role === 'pharmacien' && isActive(u) && roles.includes('pharma')) return true;
  return u.role === 'medecin' && isActive(u) && roles.includes('pro');
}

/** Page de connexion qui ramène ensuite à la page demandée (liens reçus par e-mail). */
function lienConnexion() {
  const ici = location.pathname.split('/').pop() + location.search;
  return /^[a-z0-9-]+\.html/.test(ici) && !/^(login|index|register)\.html/.test(ici)
    ? 'login.html?suite=' + encodeURIComponent(ici) : 'login.html';
}

/** Après connexion : la page demandée si elle est sûre (même site) et autorisée pour ce rôle. */
function suiteApresConnexion(u) {
  const suite = new URLSearchParams(location.search).get('suite') || '';
  if (!/^[a-z0-9-]+\.html(\?[^#]*)?$/.test(suite)) return null;
  return pageAllowed(suite.split('?')[0], u) ? suite : null;
}

/* Redirige vers la connexion si personne n'est connecté,
   et vers l'accueil adapté si la page n'est pas autorisée. */
function requireAuth(page) {
  const u = getUser();
  if (!u) { window.location.replace(lienConnexion()); return null; }
  if (page && !pageAllowed(page, u)) { window.location.replace(homeFor(u)); return null; }
  // Mot de passe temporaire remis par l'administration : à remplacer avant toute autre page.
  if (u.doitChangerMotDePasse && page !== 'compte.html') { window.location.replace('compte.html?changer=1'); return null; }
  return u;
}

async function logout() {
  DX_LIVE.stop();
  await DX_API.logout();
  window.location.href = 'index.html';
}

/* ── Navigation ─────────────────────────────────────────────── */
function navFor(u) {
  if (u.role === 'patient') return [
    { icon: 'home',        lbl: 'Accueil',          href: 'home.html' },
    { icon: 'stethoscope', lbl: 'Consultation',     href: 'consultation.html' },
    { icon: 'video',       lbl: 'Téléconsultation', href: 'teleconsultation.html', badge: 'messages' },
    { icon: 'pill',        lbl: 'Pharmacie',        href: 'pharmacie.html' },
    { icon: 'siren',       lbl: 'Urgence',          href: 'urgence.html' },
    { icon: 'settings',    lbl: 'Mon compte',       href: 'compte.html' },
  ];
  if (u.role === 'pharmacien') return [
    ...(isActive(u) ? [{ icon: 'truck', lbl: 'Commandes', href: 'officine.html', badge: 'commandes' }] : []),
    { icon: 'box',      lbl: 'Stock',                  href: 'stock.html' },
    { icon: 'tag',      lbl: 'Produits et catégories', href: 'produits.html' },
    { icon: 'history',  lbl: 'Journal',                href: 'pharmacie-journal.html' },
    { icon: 'store',    lbl: 'Mon officine',           href: 'fiche-officine.html' },
    { icon: 'settings', lbl: 'Mon compte',             href: 'compte.html' },
  ];
  if (u.role === 'controleur') return [
    { icon: 'shield-check', lbl: 'Comptes pros', href: 'comptes.html', badge: 'comptes' },
    { icon: 'settings',     lbl: 'Mon compte',   href: 'compte.html' },
  ];
  if (u.role === 'urgentiste') return [
    { icon: 'headset',  lbl: 'Régulation', href: 'urgences.html', badge: 'urgences' },
    { icon: 'settings', lbl: 'Mon compte', href: 'compte.html' },
  ];
  if (u.role === 'medecin' && !isActive(u)) return [
    { icon: 'user', lbl: 'Mon profil', href: 'profil.html' },
    { icon: 'settings', lbl: 'Mon compte', href: 'compte.html' },
  ];
  if (u.role === 'medecin') return [
    { icon: 'file',    lbl: 'Ordonnances',  href: 'forum.html',            badge: 'forum' },
    { icon: 'message', lbl: 'Consultations', href: 'teleconsultation.html', badge: 'messages' },
    { icon: 'siren',   lbl: 'Urgences',     href: 'urgences.html',         badge: 'urgences' },
    { icon: 'user',    lbl: 'Mon profil',   href: 'profil.html' },
    { icon: 'settings', lbl: 'Mon compte',  href: 'compte.html' },
  ];
  return [
    { icon: 'dashboard',    lbl: 'Tableau de bord',  href: 'admin.html' },
    { icon: 'shield-check', lbl: 'Comptes pros',     href: 'comptes.html', badge: 'comptes' },
    { icon: 'users',        lbl: 'Utilisateurs',     href: 'utilisateurs.html' },
    { icon: 'file',         lbl: 'Ordonnances',      href: 'forum.html',   badge: 'forum' },
    { icon: 'siren',        lbl: 'Urgences',         href: 'urgences.html', badge: 'urgences' },
    { icon: 'list',         lbl: "Journal d'audit",  href: 'journal.html' },
    { icon: 'settings',     lbl: 'Mon compte',       href: 'compte.html' },
  ];
}

/* Construit la barre latérale + la barre du haut, puis branche les notifications. */
function buildSidebar(activePage, title) {
  const user = requireAuth(activePage);
  if (!user) return null;
  const role = user.role || 'patient';

  renderSidebar(user, activePage);

  const main = document.querySelector('.main');
  if (main && !main.querySelector('.topbar')) {
    const today = new Date().toLocaleDateString('fr-FR', { weekday: 'long', day: 'numeric', month: 'long' });
    const bar = document.createElement('header');
    bar.className = 'topbar';
    bar.innerHTML = `
      <button class="icon-btn menu-btn" onclick="toggleNav()" aria-label="Ouvrir le menu">${icon('menu')}</button>
      <div class="crumb">${DX_CONFIG.appName} <span class="hint">/</span> <b>${esc(title || '')}</b></div>
      <div class="spacer"></div>
      <span class="date-chip">${icon('calendar', 'ico-sm')} ${today.charAt(0).toUpperCase() + today.slice(1)}</span>
      <div class="notification-wrap">
        <button class="icon-btn" id="notification-button" aria-label="Notifications" aria-expanded="false" aria-controls="notification-panel" onclick="toggleNotifications(event)">
          ${icon('bell')}<span class="notification-count" id="notification-count" hidden></span>
        </button>
        <section class="notification-panel" id="notification-panel" aria-label="Centre de notifications" hidden>
          <div class="notification-panel-head">
            <strong>Notifications</strong>
            <button class="text-link" id="notification-read-all" type="button" hidden>Tout marquer comme lu</button>
          </div>
          <div class="notification-list" id="notification-list"><p class="empty-state">Chargement…</p></div>
          <div class="notification-panel-foot">
            <button class="text-link" id="notification-browser" type="button" hidden>${icon('bell-ring', 'ico-sm')} Activer les alertes du navigateur</button>
            <a class="text-link" href="notifications.html">Voir tout l'historique ${icon('chevron-right', 'ico-sm')}</a>
          </div>
        </section>
      </div>`;
    main.prepend(bar);
  }
  if (!document.querySelector('.scrim')) {
    const s = document.createElement('div');
    s.className = 'scrim';
    s.onclick = toggleNav;
    document.body.appendChild(s);
  }
  if ((role === 'medecin' || role === 'pharmacien') && !isActive(user)) showAccountBanner(user);
  DX_NOTIF.setTitle(title);
  hydrateIcons();
  DX_NOTIF.init(user, activePage);
  return user;
}

function renderSidebar(user, activePage) {
  const sidebar = document.getElementById('sidebar');
  if (!sidebar) return;
  const role = user.role || 'patient';
  const items = navFor(user);
  sidebar.setAttribute('aria-label', 'Navigation principale');
  sidebar.innerHTML = `
    <a href="${homeFor(user)}" class="sb-logo">
      <img class="sb-logo-img" src="img/logo-docteurx-clair.png" alt="Docteur X" width="119" height="48">
    </a>
    <div class="sb-section">Menu</div>
    <nav class="sb-nav">
      ${items.map(it => `
        <a href="${it.href}" class="nav-link ${activePage === it.href ? 'active' : ''}" ${activePage === it.href ? 'aria-current="page"' : ''} ${it.badge ? `data-badge="${it.badge}"` : ''}>
          ${icon(it.icon)}<span>${it.lbl}</span>
        </a>`).join('')}
      <a href="notifications.html" class="nav-link ${activePage === 'notifications.html' ? 'active' : ''}" data-badge="notifications">
        ${icon('bell')}<span>Notifications</span>
      </a>
    </nav>
    ${role === 'patient' ? `
      <div class="sb-help">
        <strong>Besoin d'aide urgente ?</strong>
        <span>Alertez l'équipe d'urgence</span>
        <a href="urgence.html">${icon('phone', 'ico-sm')} Urgence</a>
      </div>` : ''}
    <div class="sb-user">
      <span class="avatar">${esc(initials(user.name))}</span>
      <div class="who"><strong>${esc(user.name || 'Utilisateur')}</strong><span>${ROLE_LABEL[role] || role}${(role === 'medecin' || role === 'pharmacien') && !isActive(user) ? ' · ' + (STATUT_LABEL[user.statut] || '') : ''}${role === 'urgentiste' ? (user.enGarde ? ' · en garde' : ' · hors garde') : ''}</span></div>
      <button class="icon-btn" onclick="logout()" title="Se déconnecter" aria-label="Se déconnecter">${icon('logout')}</button>
    </div>`;
}

/** Bandeau en tête de page pour un médecin dont le compte n'est pas encore actif. */
function showAccountBanner(u) {
  const page = document.querySelector('.page');
  if (!page || document.getElementById('account-banner')) return;
  const textes = {
    en_attente: ['notice-warn', 'clock', 'Vérification en cours', `L'autorité de contrôle vérifie votre numéro d'Ordre${u.numeroOrdre ? ' ' + esc(u.numeroOrdre) : ''}. Vous serez notifié dès la décision ; en attendant, ${u.role === 'pharmacien' ? 'renseignez votre stock et vos prix' : 'complétez votre profil'}.`],
    refuse: ['notice-danger', 'user-x', 'Demande refusée', `${u.motif ? 'Motif : ' + esc(u.motif) + ' ' : ''}Corrigez votre profil puis renvoyez votre demande.`],
    suspendu: ['notice-danger', 'pause', 'Compte suspendu', `${u.motif ? 'Motif : ' + esc(u.motif) + ' ' : ''}Contactez l'administration pour le réactiver.`],
  };
  const t = textes[u.statut];
  if (!t) return;
  const b = document.createElement('div');
  b.id = 'account-banner';
  b.className = `notice ${t[0]} account-banner`;
  b.setAttribute('role', 'status');
  b.innerHTML = `${icon(t[1])}<div><strong>${t[2]}</strong><span>${t[3]}</span></div>`;
  page.prepend(b);
}

function toggleNav() { document.body.classList.toggle('nav-open'); }

/* ═══════════════════════════════════════════════════════════════
   Notifications : centre, pastilles, temps réel, alertes navigateur
═══════════════════════════════════════════════════════════════ */
const NOTIF_TYPES = {
  CHAT:         { icon: 'message',      tone: 'tone-blue',   label: 'Message' },
  ORDONNANCE:   { icon: 'file',         tone: 'tone-green',  label: 'Ordonnance' },
  RENDEZ_VOUS:  { icon: 'calendar',     tone: 'tone-violet', label: 'Rendez-vous' },
  RAPPEL:       { icon: 'bell',         tone: 'tone-amber',  label: 'Rappel' },
  COMMANDE:     { icon: 'truck',        tone: 'tone-teal',   label: 'Pharmacie' },
  COMPTE:       { icon: 'user-check',   tone: 'tone-blue',   label: 'Compte' },
  VERIFICATION: { icon: 'shield-check', tone: 'tone-amber',  label: 'À vérifier' },
  URGENCE:      { icon: 'siren',        tone: 'tone-red',    label: 'Urgence' },
  URGENCE_MSG:  { icon: 'siren',        tone: 'tone-red',    label: 'Urgence' },
  APPEL:        { icon: 'phone-missed', tone: 'tone-red',    label: 'Appel manqué' },
  APPEL_URG:    { icon: 'phone-missed', tone: 'tone-red',    label: "Appel d'urgence manqué" },
  DEMANDE:      { icon: 'stethoscope',  tone: 'tone-violet', label: 'Consultation' },
};
const notifType = t => NOTIF_TYPES[t] || { icon: 'info', tone: 'tone-blue', label: 'Information' };

/** Élément de liste pour une notification (panneau et page Notifications). */
function notificationItem(n, onOpen) {
  const t = notifType(n.type);
  const item = document.createElement('button');
  item.type = 'button';
  item.className = 'notification-item' + (n.lue ? '' : ' unread');
  item.dataset.id = n.id;
  item.innerHTML = `
    <span class="tile-ico ${t.tone}">${icon(t.icon, 'ico-sm')}</span>
    <span class="notification-text">
      <strong></strong>
      <span class="notification-body"></span>
      <small><span class="notification-kind"></span> · <time></time></small>
    </span>
    ${n.lue ? '' : '<span class="unread-dot" aria-label="Non lue"></span>'}`;
  item.querySelector('strong').textContent = n.titre;
  item.querySelector('.notification-body').textContent = n.contenu;
  item.querySelector('.notification-kind').textContent = t.label;
  const time = item.querySelector('time');
  time.dateTime = n.creeLe;
  time.textContent = ago(n.creeLe);
  time.title = new Date(n.creeLe).toLocaleString('fr-FR', { dateStyle: 'full', timeStyle: 'short' });
  item.addEventListener('click', () => (onOpen || openNotification)(n));
  return item;
}

async function openNotification(n) {
  try { if (!n.lue) await DX_API.post(`/notifications/${n.id}/lecture`); } catch { /* non bloquant */ }
  const dest = n.lien || homeFor(getUser());
  const [page, query] = dest.split(/[?#]/);
  if (location.pathname.endsWith('/' + page) || location.pathname.endsWith(page) && page) {
    // Même page : on laisse la page réagir sans recharger
    window.dispatchEvent(new CustomEvent('dx:open', { detail: { notification: n, lien: dest } }));
    closeNotifications();
    DX_NOTIF.refresh();
    if (query) history.replaceState(null, '', dest);
    return;
  }
  window.location.href = dest;
}

const DX_NOTIF = (() => {
  let user = null, page = null, baseTitle = document.title, unread = 0;
  let items = [], loaded = false, loading = null;

  function setTitle(title) {
    baseTitle = `${title ? title + ' · ' : ''}${DX_CONFIG.appName}`;
    applyTitle();
  }
  function applyTitle() { document.title = (unread ? `(${unread}) ` : '') + baseTitle; }

  function setBadge(key, n) {
    document.querySelectorAll(`.nav-link[data-badge="${key}"]`).forEach(link => {
      let b = link.querySelector('.nav-badge');
      if (!n) { b?.remove(); return; }
      if (!b) { b = document.createElement('span'); b.className = 'nav-badge'; link.appendChild(b); }
      b.textContent = n > 99 ? '99+' : n;
    });
  }

  function setUnread(n) {
    unread = n;
    const count = document.getElementById('notification-count');
    const button = document.getElementById('notification-button');
    const readAll = document.getElementById('notification-read-all');
    if (count) { count.hidden = !n; count.textContent = n > 99 ? '99+' : n; }
    if (button) button.setAttribute('aria-label', n ? `Notifications, ${n} non lues` : 'Notifications');
    if (readAll) readAll.hidden = !n;
    setBadge('notifications', n);
    applyTitle();
  }

  /** Compteurs du menu + statut du compte (approbation reçue pendant la session, etc.). */
  async function refreshResume() {
    try {
      const r = await DX_API.get('/notifications/resume');
      setUnread(r.nonLues);
      setBadge('messages', (r.conversationsNonLues || 0) + (r.demandesEnAttente || 0));
      setBadge('forum', r.ordonnancesEnAttente);
      setBadge('comptes', r.comptesAVerifier);
      setBadge('urgences', r.urgencesOuvertes);
      setBadge('commandes', r.commandesATraiter);
      if (user && r.statutCompte && r.statutCompte !== (user.statut || 'actif')) await syncStatus();
      return r;
    } catch { return null; }
  }

  async function syncStatus() {
    try {
      const fresh = await DX_API.refreshUser();
      const avant = user.statut;
      user = fresh;
      if (!pageAllowed(page, fresh)) { window.location.replace(homeFor(fresh)); return; }
      renderSidebar(fresh, page);
      document.getElementById('account-banner')?.remove();
      if ((fresh.role === 'medecin' || fresh.role === 'pharmacien') && !isActive(fresh)) showAccountBanner(fresh);
      window.dispatchEvent(new CustomEvent('dx:compte', { detail: { statut: fresh.statut, avant } }));
      refreshResume();
    } catch { /* réessayé au prochain événement */ }
  }

  async function loadPanel() {
    if (loading) return loading;
    loading = (async () => {
      try {
        const data = await DX_API.get('/notifications?limite=15');
        items = data.notifications || [];
        loaded = true;
        setUnread(data.nonLues);
        renderPanel();
      } catch (e) {
        const list = document.getElementById('notification-list');
        if (list) list.innerHTML = `<p class="empty-state">${esc(e.message)}</p>`;
      } finally { loading = null; }
    })();
    return loading;
  }

  function renderPanel() {
    const list = document.getElementById('notification-list');
    if (!list) return;
    list.replaceChildren();
    if (!items.length) {
      list.innerHTML = `<div class="empty-state notification-empty">${icon('inbox')}<p>Aucune notification pour le moment.</p></div>`;
      return;
    }
    let groupe = null;
    for (const n of items) {
      const g = dayGroup(n.creeLe);
      if (g !== groupe) {
        groupe = g;
        const h = document.createElement('div');
        h.className = 'notification-group';
        h.textContent = g;
        list.appendChild(h);
      }
      list.appendChild(notificationItem(n));
    }
    const browserBtn = document.getElementById('notification-browser');
    if (browserBtn) browserBtn.hidden = !('Notification' in window) || Notification.permission !== 'default';
  }

  /** Nouvelle notification reçue en temps réel. */
  function receive(evt) {
    const n = evt.notification;
    setUnread(evt.nonLues);
    items = [n, ...items.filter(x => x.id !== n.id && !(x.type === n.type && x.referenceId === n.referenceId && !x.lue && n.compteur > 1))].slice(0, 15);
    if (loaded) renderPanel();
    refreshResume();
    window.dispatchEvent(new CustomEvent('dx:notification', { detail: n }));
    // La page peut absorber la notification (ex. conversation déjà ouverte à l'écran)
    if (typeof window.dxHandlesNotification === 'function' && window.dxHandlesNotification(n)) return;
    if (document.hidden) browserAlert(n);
    else toast(n.titre, notifType(n.type).icon, { body: n.contenu, action: 'Ouvrir', onAction: () => openNotification(n),
                                                   tone: notifType(n.type).tone, cle: `${n.type}-${n.referenceId ?? n.id}` });
  }

  function browserAlert(n) {
    if (!('Notification' in window) || Notification.permission !== 'granted') return;
    try {
      const alerte = new Notification(n.titre, { body: n.contenu, tag: `dx-${n.type}-${n.referenceId ?? n.id}`, renotify: true });
      alerte.onclick = () => { window.focus(); openNotification(n); alerte.close(); };
    } catch { /* certains navigateurs mobiles refusent hors service worker */ }
  }

  async function askBrowserPermission() {
    if (!('Notification' in window)) return;
    const r = await Notification.requestPermission();
    toast(r === 'granted' ? 'Alertes du navigateur activées.' : 'Alertes du navigateur non autorisées.', r === 'granted' ? 'check-circle' : 'info');
    renderPanel();
  }

  async function markAll() {
    try {
      await DX_API.post('/notifications/lecture-toutes');
      items = items.map(n => ({ ...n, lue: true }));
      renderPanel();
      refreshResume();
      window.dispatchEvent(new CustomEvent('dx:notifications-lues'));
    } catch (e) { toast(e.message, 'alert'); }
  }

  function init(u, activePage) {
    user = u; page = activePage;
    refreshResume();
    DX_LIVE.start();
    // Appels audio / vidéo : patients, médecins actifs et équipe d'urgence, sur toutes les pages
    if ((u.role === 'patient' || u.role === 'urgentiste' || u.role === 'admin' || (u.role === 'medecin' && isActive(u)))
        && !document.getElementById('dx-appel-js')) {
      const s = document.createElement('script');
      s.id = 'dx-appel-js'; s.src = 'appel.js?v=' + DX_CONFIG.version;
      document.head.appendChild(s);
    }
    if (!window.dxNotifBound) {
      window.dxNotifBound = true;
      document.addEventListener('click', closeNotificationsOnOutsideClick);
      document.addEventListener('keydown', e => { if (e.key === 'Escape') closeNotifications(); });
      document.addEventListener('visibilitychange', () => { if (!document.hidden) refreshResume(); });
      document.addEventListener('click', e => {
        if (e.target.closest?.('#notification-read-all')) markAll();
        if (e.target.closest?.('#notification-browser')) askBrowserPermission();
      });
      window.addEventListener('dx:compte', () => {});
    }
  }

  return { init, setTitle, refresh: refreshResume, loadPanel, receive, syncStatus, markAll,
           isLoaded: () => loaded, items: () => items };
})();

function toggleNotifications(event) {
  event?.stopPropagation();
  const panel = document.getElementById('notification-panel');
  const button = document.getElementById('notification-button');
  if (!panel) return;
  panel.hidden = !panel.hidden;
  button?.setAttribute('aria-expanded', String(!panel.hidden));
  if (!panel.hidden) DX_NOTIF.loadPanel();
}
function closeNotifications() {
  const panel = document.getElementById('notification-panel');
  if (panel && !panel.hidden) {
    panel.hidden = true;
    document.getElementById('notification-button')?.setAttribute('aria-expanded', 'false');
  }
}
function closeNotificationsOnOutsideClick(event) {
  const wrap = document.querySelector('.notification-wrap');
  if (wrap && !wrap.contains(event.target)) closeNotifications();
}

/* ── Temps réel : flux SSE (ticket à usage unique), repli sur interrogation périodique ── */
const DX_LIVE = (() => {
  let source = null, essais = 0, repli = null, relance = null, arrete = false;

  function demarrerRepli() {
    if (!repli) repli = setInterval(() => DX_NOTIF.refresh(), 30000);
  }
  function arreterRepli() { if (repli) { clearInterval(repli); repli = null; } }

  async function start() {
    if (source || arrete || !('EventSource' in window)) { if (!('EventSource' in window)) demarrerRepli(); return; }
    try {
      const { ticket } = await DX_API.post('/notifications/ticket');
      source = new EventSource(`${DX_API.base}/notifications/flux?ticket=${encodeURIComponent(ticket)}`);
      source.addEventListener('pret', () => { essais = 0; arreterRepli(); });
      source.addEventListener('notification', e => DX_NOTIF.receive(JSON.parse(e.data)));
      for (const nom of ['conversation', 'urgence', 'compte', 'appel', 'appel-signal', 'garde', 'commande', 'presence', 'demande']) {
        source.addEventListener(nom, e => {
          const detail = JSON.parse(e.data);
          if (nom === 'compte') DX_NOTIF.syncStatus();
          if (nom === 'demande') DX_NOTIF.refresh();
          window.dispatchEvent(new CustomEvent('dx:' + nom, { detail }));
        });
      }
      source.onerror = () => {
        // Le ticket est à usage unique : on ferme et on redemande un ticket.
        source?.close(); source = null;
        demarrerRepli();
        planifier();
      };
    } catch (e) {
      source = null;
      demarrerRepli();
      if (e.status !== 401) planifier();
    }
  }
  function planifier() {
    if (arrete || relance) return;
    const delai = Math.min(60000, 2000 * 2 ** essais++);
    relance = setTimeout(() => { relance = null; start(); }, delai);
  }
  function stop() {
    arrete = true;
    source?.close(); source = null;
    arreterRepli();
    if (relance) clearTimeout(relance);
  }
  window.addEventListener('pagehide', () => { source?.close(); source = null; });
  return { start, stop, connected: () => !!source };
})();

/* ── Toasts ─────────────────────────────────────────────────── */
/** toast(message, icône, { body, action, onAction, tone, duree }) */
function toast(msg, ico = 'check-circle', opts = {}) {
  let host = document.querySelector('.toast-host');
  if (!host) { host = document.createElement('div'); host.className = 'toast-host'; host.setAttribute('role', 'status'); host.setAttribute('aria-live', 'polite'); document.body.appendChild(host); }
  // Une notification regroupée remplace le toast précédent de la même source
  if (opts.cle) host.querySelector(`[data-cle="${CSS.escape(opts.cle)}"]`)?.remove();
  const t = document.createElement('div');
  t.className = 'toast' + (opts.body ? ' toast-rich' : '');
  if (opts.cle) t.dataset.cle = opts.cle;
  t.innerHTML = `${opts.tone ? `<span class="tile-ico ${opts.tone}">${icon(ico, 'ico-sm')}</span>` : icon(ico)}
    <span class="toast-text"><b></b>${opts.body ? '<small></small>' : ''}</span>
    ${opts.action ? '<button type="button" class="toast-action"></button>' : ''}
    ${opts.body ? `<button type="button" class="toast-close" aria-label="Fermer">${icon('x', 'ico-sm')}</button>` : ''}`;
  t.querySelector('b').textContent = msg;
  if (opts.body) t.querySelector('small').textContent = opts.body;
  const fermer = () => { t.classList.add('leaving'); setTimeout(() => t.remove(), 240); };
  if (opts.action) {
    const a = t.querySelector('.toast-action');
    a.textContent = opts.action;
    a.addEventListener('click', () => { fermer(); opts.onAction?.(); });
  }
  t.querySelector('.toast-close')?.addEventListener('click', fermer);
  host.appendChild(t);
  while (host.children.length > 3) host.firstElementChild.remove();
  setTimeout(fermer, opts.duree || (opts.body ? 7000 : 3200));
}

/* ── Confirmation (fenêtre de l'application, pas la boîte du navigateur) ── */
/** confirmer('Supprimer ce produit ?', { detail, ok: 'Supprimer', danger: true }) → Promise<boolean> */
function confirmer(question, opts = {}) {
  return new Promise(resolve => {
    const m = document.createElement('div');
    m.className = 'modal-backdrop show';
    m.setAttribute('role', 'alertdialog'); m.setAttribute('aria-modal', 'true');
    m.innerHTML = `<div class="modal" style="max-width:440px">
      <div class="modal-head"><h3></h3></div>
      ${opts.detail ? '<div class="modal-body"><p class="muted" style="margin:0"></p></div>' : ''}
      <div class="modal-foot"><button class="btn btn-ghost" type="button" data-non>Annuler</button>
      <button class="btn ${opts.danger ? 'btn-danger' : 'btn-primary'}" type="button" data-oui></button></div></div>`;
    m.querySelector('h3').textContent = question;
    if (opts.detail) m.querySelector('p').textContent = opts.detail;
    m.querySelector('[data-oui]').textContent = opts.ok || 'Confirmer';
    const fin = v => { m.remove(); document.removeEventListener('keydown', esc); resolve(v); };
    const esc = e => { if (e.key === 'Escape') fin(false); };
    m.addEventListener('click', e => { if (e.target === m || e.target.closest('[data-non]')) fin(false); else if (e.target.closest('[data-oui]')) fin(true); });
    document.addEventListener('keydown', esc);
    document.body.appendChild(m);
    m.querySelector('[data-oui]').focus();
  });
}

/* ── Mot de passe ──────────────────────────────────────────── */
function togglePw(btn) {
  const input = btn.parentElement.querySelector('input');
  const show = input.type === 'password';
  input.type = show ? 'text' : 'password';
  btn.innerHTML = icon(show ? 'eye-off' : 'eye');
  btn.setAttribute('aria-label', show ? 'Masquer le mot de passe' : 'Afficher le mot de passe');
}

/* ── Images protégées (photos jointes) ─────────────────────── */
async function loadProtectedImage(img, path) {
  try { img.src = await DX_API.blobUrl(path); }
  catch { img.alt = 'Photo indisponible'; img.classList.add('img-error'); }
}

document.addEventListener('DOMContentLoaded', () => hydrateIcons());

/* ── Commandes en pharmacie (patient et pharmacien) ── */
const COMMANDE_STATUTS = {
  a_confirmer: ['badge-amber', 'À confirmer par la pharmacie'],
  a_payer: ['badge-violet', 'À payer'],
  en_preparation: ['badge-blue', 'En préparation'],
  en_livraison: ['badge-blue', 'En livraison'],
  prete: ['badge-green', 'Prête au retrait'],
  livree: ['badge-gray', 'Livrée'],
  retiree: ['badge-gray', 'Retirée'],
  refusee: ['badge-red', 'Refusée'],
  annulee: ['badge-gray', 'Annulée'],
  a_verifier: ['badge-amber', 'Ordonnance à vérifier'],
};
const OPERATEURS = { mpesa: 'M-Pesa', orange: 'Orange Money', airtel: 'Airtel Money', afrimoney: 'Afrimoney' };
/** Étapes affichées dans le suivi d'une commande. */
function etapesCommande(c) {
  const fin = c.mode === 'retrait' ? ['prete', 'retiree'] : ['en_livraison', 'livree'];
  const etapes = ['a_confirmer', ...(c.modePaiement === 'mobile_money' ? ['a_payer'] : []), 'en_preparation', ...fin];
  const labels = { a_confirmer: 'Confirmée', a_payer: 'Payée', en_preparation: 'Préparée',
                   en_livraison: 'En route', livree: 'Livrée', prete: 'Prête', retiree: 'Retirée' };
  const i = etapes.indexOf(c.statut);
  const termine = c.statut === 'livree' || c.statut === 'retiree';
  return etapes.map((e, k) => ({ label: labels[e], fait: termine || (i >= 0 && k < i), actuel: !termine && k === i }));
}

/* ── Fil de discussion d'une alerte d'urgence (patient et équipe) ── */
const URGENCE_STATUTS = {
  ouverte: ['badge-red', 'En attente de prise en charge'],
  prise_en_charge: ['badge-amber', 'Prise en charge'],
  cloturee: ['badge-gray', 'Clôturée'],
};
function renderUrgenceThread(box, messages, moiId) {
  box.replaceChildren();
  for (const m of messages) {
    if (m.systeme) {
      const s = document.createElement('div');
      s.className = 'sys';
      s.textContent = `${m.contenu} · ${new Date(m.creeLe).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}`;
      box.appendChild(s);
      continue;
    }
    const mine = m.expediteurId === moiId;
    const row = document.createElement('div');
    row.className = 'msg' + (mine ? ' me' : '');
    const av = document.createElement('span');
    av.className = 'avatar';
    if (m.soignant && !mine) { av.style.background = 'var(--danger-50)'; av.style.color = 'var(--danger)'; }
    av.textContent = initials(m.expediteur);
    const bubble = document.createElement('div');
    bubble.className = 'bubble';
    const who = document.createElement('b');
    who.style.cssText = 'display:block;font-size:11.5px;margin-bottom:2px;opacity:.75';
    who.textContent = mine ? 'Vous' : m.expediteur;
    const text = document.createElement('span');
    text.textContent = m.contenu;
    const time = document.createElement('time');
    time.textContent = new Date(m.creeLe).toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' });
    bubble.append(who, text, time);
    row.append(av, bubble);
    box.appendChild(row);
  }
  box.scrollTop = box.scrollHeight;
}
