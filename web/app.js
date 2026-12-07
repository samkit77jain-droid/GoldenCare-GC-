(() => {
  'use strict';

  const STORAGE_KEY = 'goldencare_web_state_v1';
  const DEFAULT_SMS_TEMPLATE =
    'Goldencare Alert: {patient} missed {medicine} ({dosage}) scheduled at {time}. Please check on them.';

  const FORMS = ['Tablet', 'Capsule', 'Syrup', 'Injection', 'Drops', 'Inhaler', 'Cream'];
  const MEALS = ['Before food', 'After food', 'With food', 'Empty stomach', 'Anytime'];
  const COLORS = ['#0F6B66', '#2563EB', '#D97706', '#DC2626', '#7C3AED', '#059669'];

  const COPY = {
    en: {
      subtitle: 'Medication & Caretaker Companion',
      nav: { today: 'Today', medicines: 'Medicines', caretakers: 'Caretakers', patients: 'Patients', settings: 'Settings' },
      hello: (n) => `Hello, ${n}`,
      taken: 'Taken',
      missed: 'Missed',
      skipped: 'Skipped',
      pending: 'Upcoming',
      dueNow: 'Past Grace Period',
      take: 'Mark Taken',
      skip: 'Skip',
      alertCaretaker: 'Alert Caretaker',
      addMedicine: '+ Add Medicine',
      addCaretaker: '+ Add Caretaker',
      addPatient: '+ Add Patient',
      testAlert: 'Test Alert',
      emptyMeds: 'No medicines added for this patient yet.',
      emptyToday: 'No scheduled doses for this day.',
      emptyCaretakers: 'Add a family member or caretaker for missed-dose alerts.',
      browserNote: 'Web reminders & sound alarms run while this page is open. SMS & Call buttons open your phone app pre-filled (or use an HTTPS Webhook in Settings).'
    },
    hi: {
      subtitle: 'दवाई और केयरटेकर साथी',
      nav: { today: 'आज की खुराक', medicines: 'दवाइयाँ', caretakers: 'केयरटेकर', patients: 'मरीज़', settings: 'सेटिंग्स' },
      hello: (n) => `नमस्ते, ${n}`,
      taken: 'ली गई',
      missed: 'मिस हुई',
      skipped: 'छोड़ी गई',
      pending: 'बाकी',
      dueNow: 'समय निकल गया',
      take: 'ली गई',
      skip: 'छोड़ें',
      alertCaretaker: 'केयरटेकर को अलर्ट',
      addMedicine: '+ नई दवाई जोड़ें',
      addCaretaker: '+ केयरटेकर जोड़ें',
      addPatient: '+ मरीज़ जोड़ें',
      testAlert: 'अलर्ट टेस्ट',
      emptyMeds: 'इस मरीज़ के लिए अभी कोई दवाई नहीं जुड़ी है।',
      emptyToday: 'इस दिन के लिए कोई दवाई निर्धारित नहीं है।',
      emptyCaretakers: 'मिस डोज़ अलर्ट के लिए परिवार के सदस्य या केयरटेकर को जोड़ें।',
      browserNote: 'वेब रिमाइंडर और साउंड अलार्म पेज खुले रहने पर काम करते हैं। SMS और कॉल बटन आपके फोन में संदेश तैयार कर देते हैं।'
    }
  };

  function uid(prefix) {
    return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 7)}`;
  }

  function toDateKey(date) {
    const y = date.getFullYear();
    const m = String(date.getMonth() + 1).padStart(2, '0');
    const d = String(date.getDate()).padStart(2, '0');
    return `${y}-${m}-${d}`;
  }

  function defaultState() {
    const patId = uid('pat');
    return {
      selectedPatientId: patId,
      selectedDateKey: toDateKey(new Date()),
      patients: [
        {
          id: patId,
          patientName: 'Self / Family',
          patientAge: '',
          conditionName: '',
          doctorName: '',
          doctorPhone: '',
          clinicName: '',
          gracePeriodMinutes: 15,
          customSmsTemplate: DEFAULT_SMS_TEMPLATE,
          languageCode: 'en'
        }
      ],
      medications: [],
      caretakers: [],
      doseLogs: {},
      settings: {
        soundEnabled: true,
        vibrationEnabled: true,
        autoWatchEnabled: true,
        autoPromptEscalation: true,
        webhookUrl: ''
      }
    };
  }

  function sanitizeWebhookUrl(raw) {
    const s = String(raw ?? '').trim();
    if (!s) return '';
    try {
      const u = new URL(s);
      if (u.protocol !== 'https:') return '';
      const host = u.hostname.toLowerCase();
      if (
        host === 'localhost' ||
        host === '127.0.0.1' ||
        host === '::1' ||
        host.endsWith('.local') ||
        /^10\./.test(host) ||
        /^192\.168\./.test(host) ||
        /^172\.(1[6-9]|2\d|3[01])\./.test(host) ||
        /^169\.254\./.test(host)
      ) {
        return '';
      }
      return u.toString().slice(0, 500);
    } catch {
      return '';
    }
  }

  function sanitizeId(raw, prefix) {
    const s = String(raw ?? '').trim();
    return /^[a-zA-Z0-9_-]{1,64}$/.test(s) ? s : uid(prefix);
  }

  function sanitizePhone(raw) {
    const trimmed = String(raw ?? '').trim();
    if (!trimmed || /[*#;,]/.test(trimmed)) return '';
    const hasPlus = trimmed.startsWith('+');
    const digits = trimmed.replace(/\D/g, '');
    if (digits.length < 3 || digits.length > 20) return '';
    return hasPlus ? `+${digits}` : digits;
  }

  function sanitizeColor(hex) {
    const s = String(hex ?? '').trim();
    return /^#[0-9a-fA-F]{6}$/.test(s) ? s : '#0F6B66';
  }

  function sanitizeTimes(raw) {
    if (!Array.isArray(raw)) return ['08:00'];
    const clean = raw
      .map((t) => String(t ?? '').trim())
      .filter((t) => /^([01]?\d|2[0-3]):[0-5]\d$/.test(t))
      .map((t) => (t.length === 4 ? `0${t}` : t))
      .slice(0, 8);
    return clean.length ? clean : ['08:00'];
  }

  function sanitizeImportedState(parsed) {
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return null;
    if (!Array.isArray(parsed.patients) || parsed.patients.length === 0) return null;

    const patients = parsed.patients.slice(0, 25).map((p) => ({
      id: sanitizeId(p?.id, 'pat'),
      patientName: String(p?.patientName ?? 'Patient').trim().slice(0, 80) || 'Patient',
      patientAge: String(p?.patientAge ?? '').trim().slice(0, 20),
      conditionName: String(p?.conditionName ?? '').trim().slice(0, 120),
      doctorName: String(p?.doctorName ?? '').trim().slice(0, 80),
      doctorPhone: sanitizePhone(p?.doctorPhone),
      clinicName: String(p?.clinicName ?? '').trim().slice(0, 100),
      gracePeriodMinutes: Math.min(180, Math.max(1, parseInt(p?.gracePeriodMinutes, 10) || 15)),
      customSmsTemplate: String(p?.customSmsTemplate ?? DEFAULT_SMS_TEMPLATE).trim().slice(0, 300) || DEFAULT_SMS_TEMPLATE,
      languageCode: p?.languageCode === 'hi' ? 'hi' : 'en'
    }));

    const patientIds = new Set(patients.map((p) => p.id));
    const selectedPatientId = patientIds.has(parsed.selectedPatientId) ? parsed.selectedPatientId : patients[0].id;

    const medications = (Array.isArray(parsed.medications) ? parsed.medications : [])
      .slice(0, 100)
      .filter((m) => patientIds.has(m?.patientId))
      .map((m) => ({
        id: sanitizeId(m?.id, 'med'),
        patientId: m.patientId,
        name: String(m?.name ?? 'Medicine').trim().slice(0, 80) || 'Medicine',
        dosage: String(m?.dosage ?? '1 dose').trim().slice(0, 40) || '1 dose',
        form: FORMS.includes(m?.form) ? m.form : 'Tablet',
        mealRelation: MEALS.includes(m?.mealRelation) ? m.mealRelation : 'After food',
        colorHex: sanitizeColor(m?.colorHex),
        scheduleTimes: sanitizeTimes(m?.scheduleTimes),
        stockCount: Math.min(10000, Math.max(0, parseInt(m?.stockCount, 10) || 0)),
        refillThreshold: Math.min(1000, Math.max(0, parseInt(m?.refillThreshold, 10) || 5)),
        instructions: String(m?.instructions ?? '').trim().slice(0, 240),
        active: Boolean(m?.active !== false)
      }));

    const caretakers = (Array.isArray(parsed.caretakers) ? parsed.caretakers : [])
      .slice(0, 50)
      .filter((ct) => patientIds.has(ct?.patientId))
      .map((ct) => ({
        id: sanitizeId(ct?.id, 'ct'),
        patientId: ct.patientId,
        name: String(ct?.name ?? 'Caretaker').trim().slice(0, 80) || 'Caretaker',
        relationship: String(ct?.relationship ?? 'Family').trim().slice(0, 40) || 'Family',
        phoneNumber: sanitizePhone(ct?.phoneNumber),
        notes: String(ct?.notes ?? '').trim().slice(0, 200),
        primaryContact: Boolean(ct?.primaryContact)
      }))
      .filter((ct) => ct.phoneNumber.length > 0);

    const doseLogs = {};
    if (parsed.doseLogs && typeof parsed.doseLogs === 'object' && !Array.isArray(parsed.doseLogs)) {
      const entries = Object.entries(parsed.doseLogs).slice(0, 1000);
      for (const [key, val] of entries) {
        if (key === '__proto__' || key === 'constructor' || key === 'prototype') continue;
        if (!/^[a-zA-Z0-9_-]{1,128}$/.test(key)) continue;
        const status = val?.status;
        if (status !== 'TAKEN' && status !== 'SKIPPED' && status !== 'MISSED') continue;
        doseLogs[key] = {
          status,
          caretakerNotified: Boolean(val?.caretakerNotified),
          caretakerName: String(val?.caretakerName ?? '').trim().slice(0, 80),
          updatedAt: Number(val?.updatedAt) || Date.now()
        };
      }
    }

    const selectedDateKey = /^\d{4}-\d{2}-\d{2}$/.test(String(parsed.selectedDateKey ?? ''))
      ? parsed.selectedDateKey
      : toDateKey(new Date());

    const rawSettings = parsed.settings && typeof parsed.settings === 'object' ? parsed.settings : {};
    const settings = {
      soundEnabled: rawSettings.soundEnabled !== false,
      vibrationEnabled: rawSettings.vibrationEnabled !== false,
      autoWatchEnabled: rawSettings.autoWatchEnabled !== false,
      autoPromptEscalation: rawSettings.autoPromptEscalation !== false,
      webhookUrl: sanitizeWebhookUrl(rawSettings.webhookUrl)
    };

    return { selectedPatientId, selectedDateKey, patients, medications, caretakers, doseLogs, settings };
  }

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return defaultState();
      return sanitizeImportedState(JSON.parse(raw)) || defaultState();
    } catch {
      return defaultState();
    }
  }

  let state = loadState();
  let currentTab = 'today';
  let deferredInstallPrompt = null;
  let lastNotifiedKey = '';

  function saveState() {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  }

  function activePatient() {
    return state.patients.find((p) => p.id === state.selectedPatientId) || state.patients[0];
  }

  function langCopy() {
    const pat = activePatient();
    return pat && pat.languageCode === 'hi' ? COPY.hi : COPY.en;
  }

  function escapeHtml(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function showToast(msg) {
    const root = document.getElementById('toastRoot');
    root.innerHTML = `<div class="toast">${escapeHtml(msg)}</div>`;
    setTimeout(() => {
      root.innerHTML = '';
    }, 2800);
  }

  function formatSms(template, patName, medName, dosage, timeSlot) {
    return (template || DEFAULT_SMS_TEMPLATE)
      .replace(/\{patient\}/g, patName || 'Patient')
      .replace(/\{medicine\}/g, medName || 'Medicine')
      .replace(/\{dosage\}/g, dosage || '')
      .replace(/\{time\}/g, timeSlot || '');
  }

  function doseLogKey(medId, dateKey, timeSlot) {
    return `${medId}_${dateKey}_${timeSlot.replace(':', '')}`;
  }

  function isPastDueGrace(dateKey, timeSlot, graceMinutes) {
    const todayKey = toDateKey(new Date());
    if (dateKey < todayKey) return true;
    if (dateKey > todayKey) return false;
    const [hh, mm] = timeSlot.split(':').map((n) => parseInt(n, 10));
    if (Number.isNaN(hh) || Number.isNaN(mm)) return false;
    const now = new Date();
    const due = new Date();
    due.setHours(hh, mm + Number(graceMinutes || 15), 0, 0);
    return now.getTime() >= due.getTime();
  }

  function buildScheduledItems(patient) {
    const meds = state.medications.filter((m) => m.patientId === patient.id && m.active);
    const items = [];
    for (const med of meds) {
      for (const t of med.scheduleTimes || ['08:00']) {
        const key = doseLogKey(med.id, state.selectedDateKey, t);
        const log = state.doseLogs[key] || null;
        items.push({
          logId: key,
          med,
          timeSlot: t,
          dateKey: state.selectedDateKey,
          log,
          pastDue: !log && isPastDueGrace(state.selectedDateKey, t, patient.gracePeriodMinutes)
        });
      }
    }
    items.sort((a, b) => a.timeSlot.localeCompare(b.timeSlot));
    return items;
  }

  function renderPatientStrip() {
    const strip = document.getElementById('patientStrip');
    const c = langCopy();
    strip.innerHTML =
      state.patients
        .map(
          (p) => `
        <button type="button" class="patient-chip ${p.id === state.selectedPatientId ? 'active' : ''}" data-select-patient="${escapeHtml(p.id)}">
          <span>&#128100;</span>
          <span>${escapeHtml(p.patientName)}</span>
        </button>`
        )
        .join('') +
      `<button type="button" class="patient-chip" id="quickAddPatientBtn">${escapeHtml(c.addPatient)}</button>`;

    strip.querySelectorAll('[data-select-patient]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.selectedPatientId = btn.getAttribute('data-select-patient');
        saveState();
        renderAll();
      });
    });
    document.getElementById('quickAddPatientBtn').addEventListener('click', () => openPatientModal(null));
  }

  function renderNavAndHeader() {
    const c = langCopy();
    document.getElementById('topbarSubtitle').textContent = c.subtitle;
    document.querySelectorAll('.nav-item').forEach((btn) => {
      const tab = btn.getAttribute('data-tab');
      btn.classList.toggle('active', tab === currentTab);
      const lbl = btn.querySelector('[data-nav-label]');
      if (lbl && c.nav[tab]) lbl.textContent = c.nav[tab];
    });
  }

  function renderDateStrip() {
    const days = [];
    const base = new Date();
    for (let offset = -2; offset <= 4; offset++) {
      const d = new Date(base);
      d.setDate(base.getDate() + offset);
      days.push({
        key: toDateKey(d),
        dow: d.toLocaleDateString(undefined, { weekday: 'short' }),
        day: d.getDate()
      });
    }
    return `
      <div class="date-strip">
        ${days
          .map(
            (d) => `
          <button type="button" class="date-btn ${d.key === state.selectedDateKey ? 'active' : ''}" data-date-key="${d.key}">
            <span class="date-dow">${escapeHtml(d.dow)}</span>
            <span class="date-day">${d.day}</span>
          </button>`
          )
          .join('')}
      </div>
    `;
  }

  function renderToday(patient, c) {
    const items = buildScheduledItems(patient);
    const takenCount = items.filter((i) => i.log?.status === 'TAKEN').length;
    const dueCount = items.filter((i) => i.pastDue || i.log?.status === 'MISSED').length;
    const totalCount = items.length;
    const patientMeds = state.medications.filter((m) => m.patientId === patient.id);
    const lowStockMeds = patientMeds.filter((m) => m.active && Number(m.stockCount) <= Number(m.refillThreshold));
    const caretakers = state.caretakers.filter((ct) => ct.patientId === patient.id);

    const notifSupported = 'Notification' in window;
    const notifGranted = notifSupported && Notification.permission === 'granted';

    let html = `
      <div class="card hero-card">
        <div class="hero-row">
          <div>
            <h2 class="hero-title">${escapeHtml(c.hello(patient.patientName))}</h2>
            <div class="muted">${escapeHtml(patient.conditionName || 'Daily Medication Plan')}${patient.doctorName ? ' • Dr. ' + escapeHtml(patient.doctorName) : ''}</div>
          </div>
          <div class="dose-actions">
            <button type="button" class="btn btn-outline btn-sm" id="heroTestAlertBtn">${escapeHtml(c.testAlert)}</button>
            <button type="button" class="btn btn-primary btn-sm" id="heroAddMedBtn">${escapeHtml(c.addMedicine)}</button>
          </div>
        </div>
        <div class="stats-grid">
          <div class="stat-box">
            <div class="stat-val">${takenCount}/${totalCount}</div>
            <div class="stat-lbl">${escapeHtml(c.taken)}</div>
          </div>
          <div class="stat-box">
            <div class="stat-val" style="color:${dueCount > 0 ? 'var(--danger)' : 'var(--primary)'}">${dueCount}</div>
            <div class="stat-lbl">${escapeHtml(c.dueNow)}</div>
          </div>
          <div class="stat-box">
            <div class="stat-val">${caretakers.length}</div>
            <div class="stat-lbl">${escapeHtml(c.nav.caretakers)}</div>
          </div>
        </div>
      </div>
    `;

    if (notifSupported && !notifGranted) {
      html += `
        <div class="banner banner-info">
          <span>Enable browser alerts for on-screen medicine reminders while Goldencare is open.</span>
          <button type="button" class="btn btn-primary btn-sm" id="enableNotifBtn">Enable Alerts</button>
        </div>
      `;
    }

    if (lowStockMeds.length > 0) {
      html += `
        <div class="banner banner-warn">
          <span>Low stock: ${lowStockMeds.map((m) => `${escapeHtml(m.name)} (${m.stockCount} left)`).join(', ')}</span>
          <button type="button" class="btn btn-amber btn-sm" id="goMedsRefillBtn">Refill</button>
        </div>
      `;
    }

    html += renderDateStrip();

    if (items.length === 0) {
      html += `
        <div class="card empty-state">
          <p>${escapeHtml(c.emptyToday)}</p>
          <button type="button" class="btn btn-primary" id="emptyAddMedBtn">${escapeHtml(c.addMedicine)}</button>
        </div>
      `;
      return html;
    }

    html += `<div class="cards-grid">`;
    for (const item of items) {
      const status = item.log ? item.log.status : item.pastDue ? 'DUE' : 'PENDING';
      let badgeClass = 'badge-pending';
      let badgeLabel = c.pending;
      if (status === 'TAKEN') {
        badgeClass = 'badge-taken';
        badgeLabel = c.taken;
      } else if (status === 'SKIPPED') {
        badgeClass = 'badge-skipped';
        badgeLabel = c.skipped;
      } else if (status === 'MISSED') {
        badgeClass = 'badge-missed';
        badgeLabel = c.missed;
      } else if (status === 'DUE') {
        badgeClass = 'badge-due';
        badgeLabel = c.dueNow;
      }

      html += `
        <div class="card dose-card">
          <div class="dose-top">
            <div class="med-ident">
              <span class="color-dot" style="background:${escapeHtml(item.med.colorHex || '#0F6B66')}"></span>
              <div>
                <h3 class="med-name">${escapeHtml(item.med.name)}</h3>
                <div class="muted">${escapeHtml(item.timeSlot)} • ${escapeHtml(item.med.dosage)} (${escapeHtml(item.med.form)})</div>
                <div class="muted">${escapeHtml(item.med.mealRelation)} • Stock: ${Number(item.med.stockCount)}</div>
              </div>
            </div>
            <span class="badge ${badgeClass}">${escapeHtml(badgeLabel)}</span>
          </div>
          ${item.med.instructions ? `<div class="muted">${escapeHtml(item.med.instructions)}</div>` : ''}
          <div class="dose-actions">
            ${
              status !== 'TAKEN'
                ? `<button type="button" class="btn btn-success btn-sm" data-dose-action="TAKEN" data-med-id="${escapeHtml(item.med.id)}" data-time="${escapeHtml(item.timeSlot)}">${escapeHtml(c.take)}</button>`
                : ''
            }
            ${
              status !== 'SKIPPED' && status !== 'TAKEN'
                ? `<button type="button" class="btn btn-outline btn-sm" data-dose-action="SKIPPED" data-med-id="${escapeHtml(item.med.id)}" data-time="${escapeHtml(item.timeSlot)}">${escapeHtml(c.skip)}</button>`
                : ''
            }
            ${
              status === 'DUE' || status === 'MISSED'
                ? `<button type="button" class="btn btn-danger btn-sm" data-escalate-med="${escapeHtml(item.med.id)}" data-time="${escapeHtml(item.timeSlot)}">${escapeHtml(c.alertCaretaker)}</button>`
                : ''
            }
          </div>
        </div>
      `;
    }
    html += `</div>`;
    return html;
  }

  function renderMedicines(patient, c) {
    const meds = state.medications.filter((m) => m.patientId === patient.id);
    let html = `
      <div class="section-header">
        <h2 class="section-title">${escapeHtml(c.nav.medicines)} (${meds.length})</h2>
        <button type="button" class="btn btn-primary btn-sm" id="addMedBtn">${escapeHtml(c.addMedicine)}</button>
      </div>
    `;
    if (meds.length === 0) {
      html += `
        <div class="card empty-state">
          <p>${escapeHtml(c.emptyMeds)}</p>
          <button type="button" class="btn btn-primary" id="emptyMedsAddBtn">${escapeHtml(c.addMedicine)}</button>
        </div>
      `;
      return html;
    }

    html += `<div class="cards-grid">`;
    for (const m of meds) {
      const low = m.active && Number(m.stockCount) <= Number(m.refillThreshold);
      html += `
        <div class="card">
          <div class="dose-top">
            <div class="med-ident">
              <span class="color-dot" style="background:${escapeHtml(m.colorHex || '#0F6B66')}"></span>
              <div>
                <h3 class="med-name">${escapeHtml(m.name)}</h3>
                <div class="muted">${escapeHtml(m.dosage)} • ${escapeHtml(m.form)} • ${escapeHtml(m.mealRelation)}</div>
                <div class="muted">Times: ${(m.scheduleTimes || []).map(escapeHtml).join(', ')}</div>
                <div class="muted">Stock: <strong>${Number(m.stockCount)}</strong>${low ? ' (Low stock!)' : ''}</div>
              </div>
            </div>
            <span class="badge ${m.active ? 'badge-taken' : 'badge-skipped'}">${m.active ? 'Active' : 'Paused'}</span>
          </div>
          <div class="dose-actions" style="margin-top:12px">
            <button type="button" class="btn btn-soft btn-sm" data-refill-med="${escapeHtml(m.id)}">+10 Refill</button>
            <button type="button" class="btn btn-outline btn-sm" data-edit-med="${escapeHtml(m.id)}">Edit</button>
            <button type="button" class="btn btn-outline btn-sm" data-toggle-med="${escapeHtml(m.id)}">${m.active ? 'Pause' : 'Resume'}</button>
            <button type="button" class="btn btn-danger btn-sm" data-delete-med="${escapeHtml(m.id)}">Delete</button>
          </div>
        </div>
      `;
    }
    html += `</div>`;
    return html;
  }

  function renderCaretakers(patient, c) {
    const caretakers = state.caretakers.filter((ct) => ct.patientId === patient.id);
    let html = `
      <div class="banner banner-info">
        <span>${escapeHtml(c.browserNote)}</span>
      </div>
      <div class="section-header">
        <h2 class="section-title">${escapeHtml(c.nav.caretakers)} (${caretakers.length})</h2>
        <button type="button" class="btn btn-primary btn-sm" id="addCaretakerBtn">${escapeHtml(c.addCaretaker)}</button>
      </div>
    `;

    if (caretakers.length === 0) {
      html += `
        <div class="card empty-state">
          <p>${escapeHtml(c.emptyCaretakers)}</p>
          <button type="button" class="btn btn-primary" id="emptyCtAddBtn">${escapeHtml(c.addCaretaker)}</button>
        </div>
      `;
    } else {
      html += `<div class="cards-grid">`;
      for (const ct of caretakers) {
        const cleanPhone = sanitizePhone(ct.phoneNumber);
        const sampleMsg = formatSms(patient.customSmsTemplate, patient.patientName, 'Medicine', '1 dose', 'now');
        const smsHref = cleanPhone ? `sms:${encodeURIComponent(cleanPhone)}?body=${encodeURIComponent(sampleMsg)}` : '#';
        const telHref = cleanPhone ? `tel:${encodeURIComponent(cleanPhone)}` : '#';
        html += `
          <div class="card">
            <div class="dose-top">
              <div>
                <h3 class="med-name">${escapeHtml(ct.name)}</h3>
                <div class="muted">${escapeHtml(ct.relationship)} • ${escapeHtml(cleanPhone || ct.phoneNumber)}</div>
                ${ct.notes ? `<div class="muted">${escapeHtml(ct.notes)}</div>` : ''}
              </div>
              ${ct.primaryContact ? `<span class="badge badge-taken">Primary</span>` : ''}
            </div>
            <div class="dose-actions" style="margin-top:12px">
              ${cleanPhone ? `<a class="btn btn-soft btn-sm" href="${smsHref}">Send SMS</a>` : ''}
              ${cleanPhone ? `<a class="btn btn-outline btn-sm" href="${telHref}">Call</a>` : ''}
              <button type="button" class="btn btn-outline btn-sm" data-edit-ct="${escapeHtml(ct.id)}">Edit</button>
              <button type="button" class="btn btn-danger btn-sm" data-delete-ct="${escapeHtml(ct.id)}">Remove</button>
            </div>
          </div>
        `;
      }
      html += `</div>`;
    }

    html += `
      <div class="card" style="margin-top:14px">
        <h3 class="section-title" style="margin-bottom:10px">Missed-Dose Escalation Template</h3>
        <div class="form-group">
          <label for="graceInput">Grace period (minutes before missed-dose alert)</label>
          <input id="graceInput" type="number" min="1" max="180" class="form-control" value="${Number(patient.gracePeriodMinutes || 15)}" />
        </div>
        <div class="form-group">
          <label for="templateInput">SMS Alert Message ({patient}, {medicine}, {dosage}, {time})</label>
          <textarea id="templateInput" rows="3" class="form-control">${escapeHtml(patient.customSmsTemplate || DEFAULT_SMS_TEMPLATE)}</textarea>
        </div>
        <button type="button" class="btn btn-primary btn-sm" id="saveEscalationBtn">Save Alert Settings</button>
      </div>
    `;
    return html;
  }

  function renderPatients(patient, c) {
    let html = `
      <div class="section-header">
        <h2 class="section-title">${escapeHtml(c.nav.patients)} &amp; Backup</h2>
        <button type="button" class="btn btn-primary btn-sm" id="addPatientTabBtn">${escapeHtml(c.addPatient)}</button>
      </div>
      <div class="card">
        <div class="dose-top">
          <div>
            <h3 class="med-name">${escapeHtml(patient.patientName)}</h3>
            <div class="muted">Age: ${escapeHtml(patient.patientAge || '—')} • Condition: ${escapeHtml(patient.conditionName || '—')}</div>
            <div class="muted">Doctor: ${escapeHtml(patient.doctorName || '—')}${patient.doctorPhone ? ' • ' + escapeHtml(patient.doctorPhone) : ''}</div>
            <div class="muted">Clinic: ${escapeHtml(patient.clinicName || '—')}</div>
          </div>
          <span class="badge badge-pending">Active Profile</span>
        </div>
        <div class="dose-actions" style="margin-top:12px">
          <button type="button" class="btn btn-soft btn-sm" id="editCurrentPatientBtn">Edit Profile</button>
          ${sanitizePhone(patient.doctorPhone) ? `<a class="btn btn-outline btn-sm" href="tel:${encodeURIComponent(sanitizePhone(patient.doctorPhone))}">Call Doctor</a>` : ''}
          ${state.patients.length > 1 ? `<button type="button" class="btn btn-danger btn-sm" id="deleteCurrentPatientBtn">Delete Patient</button>` : ''}
        </div>
      </div>

      <div class="card">
        <h3 class="section-title" style="margin-bottom:8px">Save or Move Your Data (JSON Backup)</h3>
        <p class="muted" style="margin-top:0">All Goldencare Web records stay saved in this browser. Export a backup file anytime to transfer to another device.</p>
        <div class="dose-actions">
          <button type="button" class="btn btn-soft btn-sm" id="exportDataBtn">Export Backup</button>
          <label class="btn btn-outline btn-sm" for="importDataInput" style="cursor:pointer">Import Backup</label>
          <input id="importDataInput" type="file" accept="application/json" hidden />
        </div>
      </div>
    `;
    return html;
  }

  function renderSettings(patient, c) {
    const s = state.settings || defaultState().settings;
    const notifSupported = 'Notification' in window;
    const notifPerm = notifSupported ? Notification.permission : 'unsupported';
    const permBadge =
      notifPerm === 'granted'
        ? '<span class="badge badge-taken">Allowed</span>'
        : notifPerm === 'denied'
          ? '<span class="badge badge-missed">Blocked in Browser</span>'
          : '<span class="badge badge-due">Not Enabled</span>';
    const graceOptions = [1, 5, 10, 15, 30, 60];
    const samplePreview = formatSms(
      patient.customSmsTemplate,
      patient.patientName,
      'Metformin',
      '500 mg',
      '08:00'
    );

    return `
      <div class="section-header">
        <h2 class="section-title">${escapeHtml(c.nav.settings)} &amp; Alert Services</h2>
      </div>

      <div class="card">
        <div class="dose-top" style="margin-bottom:10px">
          <div>
            <h3 class="section-title">1. Notifications &amp; Sound Alarm</h3>
            <div class="muted">Alerts trigger with sound and vibration while Goldencare Web is open.</div>
          </div>
          ${permBadge}
        </div>
        <div class="setting-row">
          <div class="setting-info">
            <div class="setting-title">Browser Dose Notifications</div>
            <div class="muted">Shows pop-up reminder alerts for scheduled medicines.</div>
          </div>
          <button type="button" class="btn btn-soft btn-sm" id="settingsTestNotifBtn">
            ${notifPerm === 'granted' ? 'Test Notification' : 'Enable & Test'}
          </button>
        </div>
        <div class="setting-row">
          <div class="setting-info">
            <div class="setting-title">Sound Chime on Alert</div>
            <div class="muted">Plays an audible chime when a dose or missed alert triggers.</div>
          </div>
          <input type="checkbox" class="switch-input" id="settingSoundToggle" ${s.soundEnabled ? 'checked' : ''} />
        </div>
        <div class="setting-row">
          <div class="setting-info">
            <div class="setting-title">Phone Vibration</div>
            <div class="muted">Vibrates supported phones when an alert fires.</div>
          </div>
          <input type="checkbox" class="switch-input" id="settingVibrateToggle" ${s.vibrationEnabled ? 'checked' : ''} />
        </div>
      </div>

      <div class="card">
        <h3 class="section-title" style="margin-bottom:6px">2. Automatic Missed-Dose &amp; SMS / Call Service</h3>
        <div class="banner banner-info" style="margin:10px 0">
          <span>Browsers block silent background SMS &amp; auto-dialing for phone security. Enable the watcher below for automatic alerts + 1-tap SMS/Call, connect an optional HTTPS Webhook for hands-free SMS/Call, or use the <strong>Goldencare Android APK</strong> for direct phone SMS &amp; background alarms.</span>
        </div>
        <div class="setting-row">
          <div class="setting-info">
            <div class="setting-title">Auto-Detect Missed Doses</div>
            <div class="muted">Checks schedules every 15s while open and alerts after grace period.</div>
          </div>
          <input type="checkbox" class="switch-input" id="settingAutoWatchToggle" ${s.autoWatchEnabled ? 'checked' : ''} />
        </div>
        <div class="setting-row">
          <div class="setting-info">
            <div class="setting-title">Auto-Open Caretaker SMS / Call Prompt</div>
            <div class="muted">Automatically displays 1-tap Call &amp; Send SMS buttons when missed.</div>
          </div>
          <input type="checkbox" class="switch-input" id="settingAutoPromptToggle" ${s.autoPromptEscalation ? 'checked' : ''} />
        </div>

        <div class="form-group" style="margin-top:12px">
          <label>Grace Period Before Escalation</label>
          <div class="chip-row">
            ${graceOptions
              .map(
                (m) =>
                  `<button type="button" class="chip-btn ${Number(patient.gracePeriodMinutes) === m ? 'active' : ''}" data-grace-min="${m}">${m}m</button>`
              )
              .join('')}
          </div>
        </div>

        <div class="form-group">
          <label for="settingsSmsTemplate">SMS Alert Template ({patient}, {medicine}, {dosage}, {time})</label>
          <textarea id="settingsSmsTemplate" rows="3" class="form-control">${escapeHtml(patient.customSmsTemplate || DEFAULT_SMS_TEMPLATE)}</textarea>
          <div class="muted" style="margin-top:4px">Preview: ${escapeHtml(samplePreview)}</div>
        </div>

        <div class="form-group">
          <label for="settingsWebhookUrl">Optional Hands-Free Alert Webhook URL (HTTPS only — Zapier / Make / n8n / Apps Script)</label>
          <input id="settingsWebhookUrl" type="url" class="form-control" value="${escapeHtml(s.webhookUrl || '')}" placeholder="https://hook.make.com/..." />
        </div>

        <div class="dose-actions">
          <button type="button" class="btn btn-primary btn-sm" id="settingsSaveRulesBtn">Save Alert Settings</button>
          <button type="button" class="btn btn-amber btn-sm" id="settingsTestEscalationBtn">Test Missed Alert</button>
          <button type="button" class="btn btn-outline btn-sm" id="settingsTestWebhookBtn">Test Webhook</button>
        </div>
      </div>

      <div class="card">
        <h3 class="section-title" style="margin-bottom:10px">3. App Language, Install &amp; Data</h3>
        <div class="setting-row">
          <div class="setting-info">
            <div class="setting-title">Display Language</div>
            <div class="muted">Switch interface between English and हिन्दी.</div>
          </div>
          <div class="chip-row">
            <button type="button" class="chip-btn ${patient.languageCode !== 'hi' ? 'active' : ''}" data-set-lang="en">English</button>
            <button type="button" class="chip-btn ${patient.languageCode === 'hi' ? 'active' : ''}" data-set-lang="hi">हिन्दी</button>
          </div>
        </div>
        <div class="dose-actions" style="margin-top:12px">
          ${deferredInstallPrompt ? `<button type="button" class="btn btn-primary btn-sm" id="settingsInstallPwaBtn">Install App to Home Screen</button>` : ''}
          <button type="button" class="btn btn-soft btn-sm" id="exportDataBtn">Export JSON Backup</button>
          <label class="btn btn-outline btn-sm" for="importDataInput" style="cursor:pointer">Import JSON Backup</label>
          <input id="importDataInput" type="file" accept="application/json" hidden />
          <button type="button" class="btn btn-danger btn-sm" id="resetAllDataBtn">Reset Data</button>
        </div>
      </div>
    `;
  }

  function openModal(html) {
    const root = document.getElementById('modalRoot');
    root.innerHTML = `<div class="modal-backdrop" id="modalBackdrop"><div class="modal-sheet">${html}</div></div>`;
    document.getElementById('modalBackdrop').addEventListener('click', (e) => {
      if (e.target.id === 'modalBackdrop') closeModal();
    });
  }

  function closeModal() {
    document.getElementById('modalRoot').innerHTML = '';
  }

  function openMedModal(existing) {
    const patient = activePatient();
    const m = existing || {
      name: '',
      dosage: '1 tablet',
      form: 'Tablet',
      colorHex: '#0F6B66',
      mealRelation: 'After food',
      scheduleTimes: ['08:00'],
      stockCount: 30,
      refillThreshold: 5,
      instructions: ''
    };
    openModal(`
      <h2 class="section-title" style="margin-bottom:12px">${existing ? 'Edit Medicine' : 'Add Medicine'}</h2>
      <form id="medForm">
        <div class="form-group">
          <label>Medicine Name *</label>
          <input required name="name" class="form-control" value="${escapeHtml(m.name)}" placeholder="e.g. Metformin" />
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>Dosage</label>
            <input name="dosage" class="form-control" value="${escapeHtml(m.dosage)}" placeholder="500 mg" />
          </div>
          <div class="form-group">
            <label>Form</label>
            <select name="form" class="form-control">
              ${FORMS.map((f) => `<option value="${f}" ${f === m.form ? 'selected' : ''}>${f}</option>`).join('')}
            </select>
          </div>
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>Meal Timing</label>
            <select name="mealRelation" class="form-control">
              ${MEALS.map((ml) => `<option value="${ml}" ${ml === m.mealRelation ? 'selected' : ''}>${ml}</option>`).join('')}
            </select>
          </div>
          <div class="form-group">
            <label>Color Tag</label>
            <select name="colorHex" class="form-control">
              ${COLORS.map((col, idx) => `<option value="${col}" ${col === m.colorHex ? 'selected' : ''}>Color ${idx + 1}</option>`).join('')}
            </select>
          </div>
        </div>
        <div class="form-group">
          <label>Schedule Times (comma-separated 24h, e.g. 08:00, 20:00)</label>
          <input name="times" class="form-control" value="${escapeHtml((m.scheduleTimes || ['08:00']).join(', '))}" />
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>Current Stock</label>
            <input name="stockCount" type="number" min="0" class="form-control" value="${Number(m.stockCount ?? 30)}" />
          </div>
          <div class="form-group">
            <label>Refill Alert At</label>
            <input name="refillThreshold" type="number" min="0" class="form-control" value="${Number(m.refillThreshold ?? 5)}" />
          </div>
        </div>
        <div class="form-group">
          <label>Notes / Instructions</label>
          <input name="instructions" class="form-control" value="${escapeHtml(m.instructions || '')}" placeholder="Take with warm water" />
        </div>
        <div class="dose-actions" style="margin-top:14px">
          <button type="submit" class="btn btn-primary">Save Medicine</button>
          <button type="button" class="btn btn-outline" id="cancelModalBtn">Cancel</button>
        </div>
      </form>
    `);
    document.getElementById('cancelModalBtn').addEventListener('click', closeModal);
    document.getElementById('medForm').addEventListener('submit', (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      const timesRaw = String(fd.get('times') || '08:00')
        .split(',')
        .map((t) => t.trim())
        .filter((t) => /^\d{1,2}:\d{2}$/.test(t))
        .map((t) => (t.length === 4 ? '0' + t : t));
      const payload = {
        id: existing ? existing.id : uid('med'),
        patientId: patient.id,
        name: String(fd.get('name')).trim(),
        dosage: String(fd.get('dosage') || '1 dose').trim(),
        form: String(fd.get('form') || 'Tablet'),
        mealRelation: String(fd.get('mealRelation') || 'After food'),
        colorHex: String(fd.get('colorHex') || '#0F6B66'),
        scheduleTimes: timesRaw.length ? timesRaw : ['08:00'],
        stockCount: Math.max(0, parseInt(fd.get('stockCount'), 10) || 0),
        refillThreshold: Math.max(0, parseInt(fd.get('refillThreshold'), 10) || 5),
        instructions: String(fd.get('instructions') || '').trim(),
        active: existing ? existing.active : true
      };
      if (existing) {
        state.medications = state.medications.map((item) => (item.id === existing.id ? payload : item));
      } else {
        state.medications.push(payload);
      }
      saveState();
      closeModal();
      renderAll();
      showToast('Medicine saved');
    });
  }

  function openCaretakerModal(existing) {
    const patient = activePatient();
    const ct = existing || { name: '', relationship: 'Family', phoneNumber: '', primaryContact: true, notes: '' };
    openModal(`
      <h2 class="section-title" style="margin-bottom:12px">${existing ? 'Edit Caretaker' : 'Add Caretaker'}</h2>
      <form id="ctForm">
        <div class="form-group">
          <label>Name *</label>
          <input required name="name" class="form-control" value="${escapeHtml(ct.name)}" placeholder="e.g. Priya Sharma" />
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>Relationship</label>
            <input name="relationship" class="form-control" value="${escapeHtml(ct.relationship)}" placeholder="Daughter / Son" />
          </div>
          <div class="form-group">
            <label>Phone Number *</label>
            <input required name="phoneNumber" type="tel" class="form-control" value="${escapeHtml(ct.phoneNumber)}" placeholder="+919876543210" />
          </div>
        </div>
        <div class="form-group">
          <label>Notes</label>
          <input name="notes" class="form-control" value="${escapeHtml(ct.notes || '')}" placeholder="Lives nearby" />
        </div>
        <label class="check-row">
          <input type="checkbox" name="primaryContact" ${ct.primaryContact ? 'checked' : ''} />
          <span>Primary emergency contact</span>
        </label>
        <div class="dose-actions" style="margin-top:14px">
          <button type="submit" class="btn btn-primary">Save Caretaker</button>
          <button type="button" class="btn btn-outline" id="cancelModalBtn">Cancel</button>
        </div>
      </form>
    `);
    document.getElementById('cancelModalBtn').addEventListener('click', closeModal);
    document.getElementById('ctForm').addEventListener('submit', (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      const isPrimary = fd.get('primaryContact') === 'on';
      const payload = {
        id: existing ? existing.id : uid('ct'),
        patientId: patient.id,
        name: String(fd.get('name')).trim(),
        relationship: String(fd.get('relationship') || 'Family').trim(),
        phoneNumber: String(fd.get('phoneNumber')).trim(),
        notes: String(fd.get('notes') || '').trim(),
        primaryContact: isPrimary
      };
      if (isPrimary) {
        state.caretakers = state.caretakers.map((item) =>
          item.patientId === patient.id ? { ...item, primaryContact: false } : item
        );
      }
      if (existing) {
        state.caretakers = state.caretakers.map((item) => (item.id === existing.id ? payload : item));
      } else {
        state.caretakers.push(payload);
      }
      saveState();
      closeModal();
      renderAll();
      showToast('Caretaker saved');
    });
  }

  function openPatientModal(existing) {
    const p = existing || {
      patientName: '',
      patientAge: '',
      conditionName: '',
      doctorName: '',
      doctorPhone: '',
      clinicName: '',
      gracePeriodMinutes: 15,
      customSmsTemplate: DEFAULT_SMS_TEMPLATE,
      languageCode: activePatient()?.languageCode || 'en'
    };
    openModal(`
      <h2 class="section-title" style="margin-bottom:12px">${existing ? 'Edit Patient Profile' : 'Add Patient Profile'}</h2>
      <form id="patForm">
        <div class="form-row">
          <div class="form-group">
            <label>Patient Name *</label>
            <input required name="patientName" class="form-control" value="${escapeHtml(p.patientName)}" placeholder="e.g. Dada Ji" />
          </div>
          <div class="form-group">
            <label>Age</label>
            <input name="patientAge" class="form-control" value="${escapeHtml(p.patientAge || '')}" placeholder="72" />
          </div>
        </div>
        <div class="form-group">
          <label>Condition / Care Focus</label>
          <input name="conditionName" class="form-control" value="${escapeHtml(p.conditionName || '')}" placeholder="Diabetes &amp; BP" />
        </div>
        <div class="form-row">
          <div class="form-group">
            <label>Doctor Name</label>
            <input name="doctorName" class="form-control" value="${escapeHtml(p.doctorName || '')}" />
          </div>
          <div class="form-group">
            <label>Doctor Phone</label>
            <input name="doctorPhone" type="tel" class="form-control" value="${escapeHtml(p.doctorPhone || '')}" />
          </div>
        </div>
        <div class="form-group">
          <label>Clinic / Hospital</label>
          <input name="clinicName" class="form-control" value="${escapeHtml(p.clinicName || '')}" />
        </div>
        <div class="dose-actions" style="margin-top:14px">
          <button type="submit" class="btn btn-primary">Save Patient</button>
          <button type="button" class="btn btn-outline" id="cancelModalBtn">Cancel</button>
        </div>
      </form>
    `);
    document.getElementById('cancelModalBtn').addEventListener('click', closeModal);
    document.getElementById('patForm').addEventListener('submit', (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      const payload = {
        ...p,
        id: existing ? existing.id : uid('pat'),
        patientName: String(fd.get('patientName')).trim(),
        patientAge: String(fd.get('patientAge') || '').trim(),
        conditionName: String(fd.get('conditionName') || '').trim(),
        doctorName: String(fd.get('doctorName') || '').trim(),
        doctorPhone: String(fd.get('doctorPhone') || '').trim(),
        clinicName: String(fd.get('clinicName') || '').trim()
      };
      if (existing) {
        state.patients = state.patients.map((item) => (item.id === existing.id ? payload : item));
      } else {
        state.patients.push(payload);
        state.selectedPatientId = payload.id;
      }
      saveState();
      closeModal();
      renderAll();
      showToast('Patient saved');
    });
  }

  function playAlertTone() {
    if (!state.settings?.soundEnabled) return;
    try {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (!AudioCtx) return;
      const ctx = new AudioCtx();
      const notes = [587.33, 783.99, 880];
      notes.forEach((freq, idx) => {
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        osc.type = 'sine';
        osc.frequency.value = freq;
        gain.gain.setValueAtTime(0.001, ctx.currentTime + idx * 0.16);
        gain.gain.exponentialRampToValueAtTime(0.18, ctx.currentTime + idx * 0.16 + 0.03);
        gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + idx * 0.16 + 0.15);
        osc.connect(gain);
        gain.connect(ctx.destination);
        osc.start(ctx.currentTime + idx * 0.16);
        osc.stop(ctx.currentTime + idx * 0.16 + 0.16);
      });
    } catch {
    }
  }

  function vibrateDevice() {
    if (!state.settings?.vibrationEnabled) return;
    try {
      if (navigator.vibrate) navigator.vibrate([260, 120, 260]);
    } catch {
    }
  }

  async function sendWebhookAlert(payload) {
    const url = sanitizeWebhookUrl(state.settings?.webhookUrl);
    if (!url) return false;
    try {
      const res = await fetch(url, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload)
      });
      return res.ok;
    } catch {
      return false;
    }
  }

  async function showDeviceNotification(title, body) {
    if (!('Notification' in window) || Notification.permission !== 'granted') return false;
    const options = {
      body,
      icon: './icon.svg',
      badge: './icon.svg',
      vibrate: state.settings?.vibrationEnabled ? [260, 120, 260] : undefined,
      renotify: true,
      tag: 'goldencare-alert'
    };
    try {
      if ('serviceWorker' in navigator) {
        const reg = await navigator.serviceWorker.ready;
        if (reg && typeof reg.showNotification === 'function') {
          await reg.showNotification(title, options);
          return true;
        }
      }
    } catch {
    }
    try {
      new Notification(title, options);
      return true;
    } catch {
      return false;
    }
  }

  function triggerSampleAlert(patient) {
    playAlertTone();
    vibrateDevice();
    if ('Notification' in window && Notification.permission === 'granted') {
      showDeviceNotification(
        `Goldencare Reminder: ${patient.patientName}`,
        'Sample medicine alert — Time for your scheduled dose.'
      );
      showToast('Test notification + sound alert sent');
    } else if ('Notification' in window && Notification.permission !== 'denied') {
      Notification.requestPermission().then((perm) => {
        if (perm === 'granted') {
          showDeviceNotification(
            `Goldencare Reminder: ${patient.patientName}`,
            'Notifications are now enabled for Goldencare.'
          );
        }
        renderAll();
      });
    } else {
      showToast('Sound & vibration test played');
    }
  }

  function openEscalationModal(med, timeSlot) {
    const patient = activePatient();
    const caretakers = state.caretakers.filter((ct) => ct.patientId === patient.id);
    if (caretakers.length === 0) {
      showToast('Add a caretaker first in the Caretakers tab.');
      currentTab = 'caretakers';
      renderAll();
      return;
    }
    const primary = caretakers.find((ct) => ct.primaryContact) || caretakers[0];
    const cleanPhone = sanitizePhone(primary.phoneNumber);
    const msg = formatSms(patient.customSmsTemplate, patient.patientName, med.name, med.dosage, timeSlot);
    const key = doseLogKey(med.id, state.selectedDateKey, timeSlot);
    state.doseLogs[key] = {
      status: 'MISSED',
      caretakerNotified: true,
      caretakerName: primary.name,
      updatedAt: Date.now()
    };
    saveState();
    renderAll();
    playAlertTone();
    vibrateDevice();
    sendWebhookAlert({
      event: 'missed_dose',
      patientName: patient.patientName,
      medicineName: med.name,
      dosage: med.dosage,
      scheduledTime: timeSlot,
      caretakerName: primary.name,
      caretakerPhone: cleanPhone,
      message: msg,
      timestamp: new Date().toISOString()
    });

    openModal(`
      <h2 class="section-title" style="margin-bottom:8px">Alert Caretaker</h2>
      <p class="muted">Marked dose as missed. Choose how to reach <strong>${escapeHtml(primary.name)}</strong> (${escapeHtml(cleanPhone || primary.phoneNumber)}):</p>
      <div class="card" style="background:var(--surface-soft);box-shadow:none">${escapeHtml(msg)}</div>
      <div class="dose-actions">
        ${cleanPhone ? `<a class="btn btn-primary" href="sms:${encodeURIComponent(cleanPhone)}?body=${encodeURIComponent(msg)}">Send SMS Alert</a>` : ''}
        ${cleanPhone ? `<a class="btn btn-soft" href="tel:${encodeURIComponent(cleanPhone)}">Call Caretaker</a>` : ''}
        <button type="button" class="btn btn-outline" id="closeEscBtn">Done</button>
      </div>
    `);
    document.getElementById('closeEscBtn').addEventListener('click', closeModal);
  }

  function attachTabListeners() {
    const patient = activePatient();

    document.querySelectorAll('[data-date-key]').forEach((btn) => {
      btn.addEventListener('click', () => {
        state.selectedDateKey = btn.getAttribute('data-date-key');
        saveState();
        renderAll();
      });
    });

    document.querySelectorAll('[data-dose-action]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const status = btn.getAttribute('data-dose-action');
        const medId = btn.getAttribute('data-med-id');
        const timeSlot = btn.getAttribute('data-time');
        const key = doseLogKey(medId, state.selectedDateKey, timeSlot);
        const prev = state.doseLogs[key];
        state.doseLogs[key] = { status, updatedAt: Date.now() };
        if (status === 'TAKEN' && prev?.status !== 'TAKEN') {
          state.medications = state.medications.map((m) =>
            m.id === medId ? { ...m, stockCount: Math.max(0, Number(m.stockCount) - 1) } : m
          );
        }
        saveState();
        renderAll();
        showToast(status === 'TAKEN' ? 'Marked as taken' : 'Dose skipped');
      });
    });

    document.querySelectorAll('[data-escalate-med]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const med = state.medications.find((m) => m.id === btn.getAttribute('data-escalate-med'));
        if (med) openEscalationModal(med, btn.getAttribute('data-time'));
      });
    });

    ['heroAddMedBtn', 'emptyAddMedBtn', 'addMedBtn', 'emptyMedsAddBtn'].forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.addEventListener('click', () => openMedModal(null));
    });

    const heroTestBtn = document.getElementById('heroTestAlertBtn');
    if (heroTestBtn) heroTestBtn.addEventListener('click', () => triggerSampleAlert(patient));

    const goRefill = document.getElementById('goMedsRefillBtn');
    if (goRefill) {
      goRefill.addEventListener('click', () => {
        currentTab = 'medicines';
        renderAll();
      });
    }

    const notifBtn = document.getElementById('enableNotifBtn');
    if (notifBtn && 'Notification' in window) {
      notifBtn.addEventListener('click', async () => {
        const perm = await Notification.requestPermission();
        renderAll();
        showToast(perm === 'granted' ? 'Browser reminders enabled' : 'Notification permission declined');
      });
    }

    document.querySelectorAll('[data-refill-med]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const medId = btn.getAttribute('data-refill-med');
        state.medications = state.medications.map((m) =>
          m.id === medId ? { ...m, stockCount: Number(m.stockCount) + 10 } : m
        );
        saveState();
        renderAll();
        showToast('+10 added to stock');
      });
    });

    document.querySelectorAll('[data-edit-med]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const med = state.medications.find((m) => m.id === btn.getAttribute('data-edit-med'));
        if (med) openMedModal(med);
      });
    });

    document.querySelectorAll('[data-toggle-med]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const medId = btn.getAttribute('data-toggle-med');
        state.medications = state.medications.map((m) => (m.id === medId ? { ...m, active: !m.active } : m));
        saveState();
        renderAll();
      });
    });

    document.querySelectorAll('[data-delete-med]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const medId = btn.getAttribute('data-delete-med');
        state.medications = state.medications.filter((m) => m.id !== medId);
        saveState();
        renderAll();
        showToast('Medicine removed');
      });
    });

    ['addCaretakerBtn', 'emptyCtAddBtn'].forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.addEventListener('click', () => openCaretakerModal(null));
    });

    document.querySelectorAll('[data-edit-ct]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const ct = state.caretakers.find((item) => item.id === btn.getAttribute('data-edit-ct'));
        if (ct) openCaretakerModal(ct);
      });
    });

    document.querySelectorAll('[data-delete-ct]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const ctId = btn.getAttribute('data-delete-ct');
        state.caretakers = state.caretakers.filter((item) => item.id !== ctId);
        saveState();
        renderAll();
        showToast('Caretaker removed');
      });
    });

    const saveEscBtn = document.getElementById('saveEscalationBtn');
    if (saveEscBtn) {
      saveEscBtn.addEventListener('click', () => {
        const grace = Math.max(1, parseInt(document.getElementById('graceInput').value, 10) || 15);
        const tpl = document.getElementById('templateInput').value.trim() || DEFAULT_SMS_TEMPLATE;
        state.patients = state.patients.map((p) =>
          p.id === patient.id ? { ...p, gracePeriodMinutes: grace, customSmsTemplate: tpl } : p
        );
        saveState();
        showToast('Alert settings saved');
      });
    }

    const addPatBtn = document.getElementById('addPatientTabBtn');
    if (addPatBtn) addPatBtn.addEventListener('click', () => openPatientModal(null));

    const editPatBtn = document.getElementById('editCurrentPatientBtn');
    if (editPatBtn) editPatBtn.addEventListener('click', () => openPatientModal(patient));

    const delPatBtn = document.getElementById('deleteCurrentPatientBtn');
    if (delPatBtn) {
      delPatBtn.addEventListener('click', () => {
        if (state.patients.length <= 1) return;
        state.patients = state.patients.filter((p) => p.id !== patient.id);
        state.medications = state.medications.filter((m) => m.patientId !== patient.id);
        state.caretakers = state.caretakers.filter((ct) => ct.patientId !== patient.id);
        state.selectedPatientId = state.patients[0].id;
        saveState();
        renderAll();
        showToast('Patient deleted');
      });
    }

    const exportBtn = document.getElementById('exportDataBtn');
    if (exportBtn) {
      exportBtn.addEventListener('click', () => {
        const blob = new Blob([JSON.stringify(state, null, 2)], { type: 'application/json' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `goldencare-backup-${toDateKey(new Date())}.json`;
        a.click();
        URL.revokeObjectURL(url);
      });
    }

    const importInput = document.getElementById('importDataInput');
    if (importInput) {
      importInput.addEventListener('change', (e) => {
        const file = e.target.files?.[0];
        if (!file) return;
        if (file.size > 2 * 1024 * 1024) {
          showToast('Backup file too large (max 2 MB)');
          return;
        }
        const reader = new FileReader();
        reader.onload = () => {
          try {
            const sanitized = sanitizeImportedState(JSON.parse(String(reader.result)));
            if (sanitized) {
              state = sanitized;
              saveState();
              renderAll();
              showToast('Backup restored');
            } else {
              showToast('Invalid backup file');
            }
          } catch {
            showToast('Could not read backup file');
          }
        };
        reader.readAsText(file);
      });
    }

    const testNotifBtn = document.getElementById('settingsTestNotifBtn');
    if (testNotifBtn) testNotifBtn.addEventListener('click', () => triggerSampleAlert(patient));

    const bindSettingSwitch = (id, key) => {
      const el = document.getElementById(id);
      if (el) {
        el.addEventListener('change', () => {
          state.settings = { ...(state.settings || defaultState().settings), [key]: Boolean(el.checked) };
          saveState();
          showToast('Setting updated');
        });
      }
    };
    bindSettingSwitch('settingSoundToggle', 'soundEnabled');
    bindSettingSwitch('settingVibrateToggle', 'vibrationEnabled');
    bindSettingSwitch('settingAutoWatchToggle', 'autoWatchEnabled');
    bindSettingSwitch('settingAutoPromptToggle', 'autoPromptEscalation');

    document.querySelectorAll('[data-grace-min]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const mins = Math.min(180, Math.max(1, parseInt(btn.getAttribute('data-grace-min'), 10) || 15));
        state.patients = state.patients.map((p) => (p.id === patient.id ? { ...p, gracePeriodMinutes: mins } : p));
        saveState();
        renderAll();
        showToast(`Grace period set to ${mins}m`);
      });
    });

    document.querySelectorAll('[data-set-lang]').forEach((btn) => {
      btn.addEventListener('click', () => {
        const lang = btn.getAttribute('data-set-lang') === 'hi' ? 'hi' : 'en';
        state.patients = state.patients.map((p) => (p.id === patient.id ? { ...p, languageCode: lang } : p));
        saveState();
        renderAll();
      });
    });

    const saveRulesBtn = document.getElementById('settingsSaveRulesBtn');
    if (saveRulesBtn) {
      saveRulesBtn.addEventListener('click', () => {
        const tpl = document.getElementById('settingsSmsTemplate').value.trim().slice(0, 300) || DEFAULT_SMS_TEMPLATE;
        const rawUrl = document.getElementById('settingsWebhookUrl').value.trim();
        const cleanUrl = sanitizeWebhookUrl(rawUrl);
        if (rawUrl && !cleanUrl) {
          showToast('Webhook URL must be a public https:// address');
          return;
        }
        state.patients = state.patients.map((p) => (p.id === patient.id ? { ...p, customSmsTemplate: tpl } : p));
        state.settings = { ...(state.settings || defaultState().settings), webhookUrl: cleanUrl };
        saveState();
        renderAll();
        showToast('Alert settings saved');
      });
    }

    const testEscBtn = document.getElementById('settingsTestEscalationBtn');
    if (testEscBtn) {
      testEscBtn.addEventListener('click', () => {
        const sampleMed = state.medications.find((m) => m.patientId === patient.id && m.active) || {
          id: 'sample_med',
          name: 'Metformin',
          dosage: '500 mg'
        };
        openEscalationModal(sampleMed, '08:00');
      });
    }

    const testWebhookBtn = document.getElementById('settingsTestWebhookBtn');
    if (testWebhookBtn) {
      testWebhookBtn.addEventListener('click', async () => {
        const rawUrl = document.getElementById('settingsWebhookUrl').value.trim();
        const cleanUrl = sanitizeWebhookUrl(rawUrl);
        if (!cleanUrl) {
          showToast('Enter a valid https:// webhook URL first');
          return;
        }
        state.settings = { ...(state.settings || defaultState().settings), webhookUrl: cleanUrl };
        saveState();
        const ok = await sendWebhookAlert({
          event: 'test_alert',
          patientName: patient.patientName,
          message: `Test alert from Goldencare Web for ${patient.patientName}`,
          timestamp: new Date().toISOString()
        });
        showToast(ok ? 'Webhook responded OK' : 'Webhook failed or blocked by CORS');
      });
    }

    const settingsInstallBtn = document.getElementById('settingsInstallPwaBtn');
    if (settingsInstallBtn && deferredInstallPrompt) {
      settingsInstallBtn.addEventListener('click', async () => {
        await deferredInstallPrompt.prompt();
        deferredInstallPrompt = null;
        renderAll();
      });
    }

    const resetBtn = document.getElementById('resetAllDataBtn');
    if (resetBtn) {
      resetBtn.addEventListener('click', () => {
        if (!window.confirm('Clear all Goldencare Web patients, medicines, and logs in this browser?')) return;
        state = defaultState();
        saveState();
        renderAll();
        showToast('App data reset');
      });
    }
  }

  function renderAll() {
    const patient = activePatient();
    const c = langCopy();
    renderNavAndHeader();
    renderPatientStrip();
    const content = document.getElementById('appContent');
    if (currentTab === 'today') content.innerHTML = renderToday(patient, c);
    else if (currentTab === 'medicines') content.innerHTML = renderMedicines(patient, c);
    else if (currentTab === 'caretakers') content.innerHTML = renderCaretakers(patient, c);
    else if (currentTab === 'patients') content.innerHTML = renderPatients(patient, c);
    else content.innerHTML = renderSettings(patient, c);
    attachTabListeners();
  }

  function checkForegroundReminder() {
    const now = new Date();
    const hhmm = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
    const today = toDateKey(now);
    const stamp = `${today}_${hhmm}`;
    const notifGranted = 'Notification' in window && Notification.permission === 'granted';

    if (lastNotifiedKey !== stamp) {
      for (const pat of state.patients) {
        const meds = state.medications.filter((m) => m.patientId === pat.id && m.active);
        for (const med of meds) {
          if ((med.scheduleTimes || []).includes(hhmm)) {
            const log = state.doseLogs[doseLogKey(med.id, today, hhmm)];
            if (!log) {
              lastNotifiedKey = stamp;
              playAlertTone();
              vibrateDevice();
              if (notifGranted) {
                showDeviceNotification(
                  `Goldencare: ${pat.patientName}`,
                  `Time for ${med.name} (${med.dosage}) — ${med.mealRelation}`
                );
              }
            }
          }
        }
      }
    }

    if (!state.settings?.autoWatchEnabled) return;
    for (const pat of state.patients) {
      const meds = state.medications.filter((m) => m.patientId === pat.id && m.active);
      const caretakers = state.caretakers.filter((ct) => ct.patientId === pat.id);
      const primary = caretakers.find((ct) => ct.primaryContact) || caretakers[0];
      for (const med of meds) {
        for (const t of med.scheduleTimes || []) {
          const key = doseLogKey(med.id, today, t);
          if (state.doseLogs[key]) continue;
          if (isPastDueGrace(today, t, pat.gracePeriodMinutes)) {
            const msg = formatSms(pat.customSmsTemplate, pat.patientName, med.name, med.dosage, t);
            state.doseLogs[key] = {
              status: 'MISSED',
              caretakerNotified: Boolean(primary),
              caretakerName: primary?.name || '',
              updatedAt: Date.now()
            };
            saveState();
            playAlertTone();
            vibrateDevice();
            if (notifGranted) {
              showDeviceNotification(`Missed Dose: ${pat.patientName}`, msg);
            }
            if (primary) {
              sendWebhookAlert({
                event: 'missed_dose',
                patientName: pat.patientName,
                medicineName: med.name,
                dosage: med.dosage,
                scheduledTime: t,
                caretakerName: primary.name,
                caretakerPhone: sanitizePhone(primary.phoneNumber),
                message: msg,
                timestamp: new Date().toISOString()
              });
            }
            renderAll();
            if (state.settings?.autoPromptEscalation && pat.id === activePatient().id && primary) {
              openEscalationModal(med, t);
              return;
            }
          }
        }
      }
    }
  }

  document.querySelectorAll('.nav-item').forEach((btn) => {
    btn.addEventListener('click', () => {
      currentTab = btn.getAttribute('data-tab');
      renderAll();
    });
  });

  document.getElementById('openSettingsQuickBtn').addEventListener('click', () => {
    currentTab = 'settings';
    renderAll();
  });

  document.getElementById('langToggleBtn').addEventListener('click', () => {
    const pat = activePatient();
    const nextLang = pat.languageCode === 'hi' ? 'en' : 'hi';
    state.patients = state.patients.map((p) => (p.id === pat.id ? { ...p, languageCode: nextLang } : p));
    saveState();
    renderAll();
    showToast(nextLang === 'hi' ? 'भाषा: हिन्दी' : 'Language: English');
  });

  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
    const installBtn = document.getElementById('installPwaBtn');
    installBtn.hidden = false;
    installBtn.onclick = async () => {
      installBtn.hidden = true;
      await deferredInstallPrompt.prompt();
      deferredInstallPrompt = null;
      renderAll();
    };
  });

  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  }

  renderAll();
  setInterval(checkForegroundReminder, 15000);
})();
