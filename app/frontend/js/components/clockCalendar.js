/**
 * js/components/clockCalendar.js
 * Right-hand panel with a live clock (exact date and time) and a month calendar.
 * Shown on every dashboard page for signed-in users on wide screens.
 */
let clockTimer = null;
let calView = null; // first day of the month the calendar is showing
let calSel = null;  // selected date (YYYY-MM-DD) whose schedule is listed under the calendar

/** Shows or hides the right panel. Called from renderNav() on every render. */
function renderRail() {
    const rail = $("#rail"), u = currentUser(), shell = $(".shell");
    const show = !!(u && u.role && u.done);
    rail.hidden = !show;
    $("#calbtn").hidden = !show;
    shell.dataset.rail = show ? "on" : "off";
    if (!show) {
        closeCalPage();
        clearInterval(clockTimer);
        rail.innerHTML = "";
        return;
    }
    if (rail.firstChild) {
        return; // already built, so the clock keeps ticking and the month stays put
    }
    const now = new Date();
    calView = new Date(now.getFullYear(), now.getMonth(), 1);
    rail.innerHTML = `<h2 class="rail-title">Calendar</h2>
  <div class="clock-card" id="clk" role="timer" aria-label="Current date and time"><div class="clock-time" id="clk-t"></div><div class="clock-date" id="clk-d"></div></div>
  <div class="cal" id="cal"></div>
  <div class="sched-card" id="sched" aria-live="polite"></div>`;
    drawCalendar();
    tickClock();
    clockTimer = setInterval(tickClock, 1000);
}

/** Updates the clock every second and redraws the calendar when the day changes. */
function tickClock() {
    const t = $("#clk-t");
    if (!t) {
        clearInterval(clockTimer);
        return;
    }
    const now = new Date();
    t.textContent = now.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" });
    $("#clk-d").textContent = now.toLocaleDateString([], { weekday: "long", year: "numeric", month: "long", day: "numeric" });
    if ($("#cal").dataset.today !== now.toDateString() || $("#cal").dataset.sched !== schedSignature()) {
        drawCalendar();
    }
}

/** The signed-in user's pending and confirmed bookings (as student or as professor). */
function mySchedules() {
    const u = currentUser();
    if (!u) {
        return [];
    }
    return DB.requests
        .filter(r => ["pending", "confirmed"].includes(r.status) && (r.studentId === u.id || r.professorId === u.id))
        .sort((a, b) => a.day.localeCompare(b.day) || a.time.localeCompare(b.time));
}

/** Changes whenever a booking is added, moved or cancelled, so the calendar knows to redraw. */
const schedSignature = () => mySchedules().map(r => r.id + r.day + r.time + r.status).join("|");

/** HTML for the list of schedules on the selected date (shown under the calendar). */
function dayDetailHtml(list) {
    if (!calSel) {
        return '<div class="mute small">Click a date to see its schedule.</div>';
    }
    const u = currentUser();
    const title = new Date(calSel + "T00:00").toLocaleDateString([], { weekday: "long", year: "numeric", month: "long", day: "numeric" });
    const items = list.filter(r => r.day === calSel).map(r => {
        const other = r.studentId === u.id ? "Professor: " + r.professor : "Student: " + r.student;
        return `<div class="req"><b>${formatTime(r.time)}</b> · ${escapeHtml(r.subject)} <span class="badge ${r.status}">${r.status}</span><div class="mute small">${escapeHtml(other)}</div></div>`;
    }).join("");
    return `<div class="cal-detail-title">${title}</div>${items || '<div class="mute small">No schedule on this day.</div>'}`;
}

/** Month grid with today highlighted, a red corner on days with a schedule, and a clickable day list. */
function drawCalendar() {
    const cal = $("#cal"), now = new Date(), y = calView.getFullYear(), m = calView.getMonth();
    const lead = (new Date(y, m, 1).getDay() + 6) % 7, total = new Date(y, m + 1, 0).getDate();
    const sched = mySchedules(), booked = new Set(sched.map(r => r.day));
    const cells = Array(lead).fill("<span></span>");
    for (let d = 1; d <= total; d++) {
        const key = `${y}-${pad(m + 1)}-${pad(d)}`;
        const today = d === now.getDate() && m === now.getMonth() && y === now.getFullYear();
        const cls = [today ? "today" : "", booked.has(key) ? "has-sched" : "", key === calSel ? "sel" : ""].filter(Boolean).join(" ");
        cells.push(`<span class="${cls}" data-date="${key}" role="button" tabindex="0" ${today ? 'aria-current="date"' : ""} ${booked.has(key) ? 'title="You have a schedule on this day"' : ""}>${d}</span>`);
    }
    cal.dataset.today = now.toDateString();
    cal.dataset.sched = schedSignature();
    cal.innerHTML = `<div class="cal-head"><button id="cprev" aria-label="Previous month">‹</button><b>${calView.toLocaleDateString([], { month: "long", year: "numeric" })}</b><button id="cnext" aria-label="Next month">›</button></div>
  <div class="cal-grid">${DAYS.map(d => `<i>${d.slice(0, 2)}</i>`).join("")}${cells.join("")}</div>
  <button class="link" id="ctoday">Today</button>`;
    $("#sched").innerHTML = dayDetailHtml(sched);
    $("#cprev").onclick = () => { calView = new Date(y, m - 1, 1); drawCalendar(); };
    $("#cnext").onclick = () => { calView = new Date(y, m + 1, 1); drawCalendar(); };
    $("#ctoday").onclick = () => { calView = new Date(now.getFullYear(), now.getMonth(), 1); calSel = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`; drawCalendar(); };
    cal.querySelectorAll("[data-date]").forEach(el => {
        const pick = () => { calSel = el.dataset.date; drawCalendar(); const again = cal.querySelector(`[data-date="${calSel}"]`); if (again) { again.focus(); } };
        el.onclick = pick;
        el.onkeydown = e => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); pick(); } };
    });
}

/* ---------- Phone size only: the calendar icon in the header opens this panel as its own page ---------- */
const calBtn = $("#calbtn");

/** Keeps the page above the bottom navigation bar so the bar is never covered. */
function fitCalPage() {
    const rail = $("#rail");
    rail.style.bottom = rail.classList.contains("open") ? $("#mainnav").offsetHeight + "px" : "";
}

function closeCalPage() {
    $("#rail").classList.remove("open");
    calBtn.classList.remove("on");
    calBtn.setAttribute("aria-expanded", "false");
    fitCalPage();
}

function openCalPage() {
    if (typeof closeNotif === "function") {
        closeNotif();
    }
    closeDrawer();
    $("#rail").classList.add("open");
    calBtn.classList.add("on");
    calBtn.setAttribute("aria-expanded", "true");
    fitCalPage();
    $("#rail").scrollTop = 0;
}

calBtn.onclick = () => ($("#rail").classList.contains("open") ? closeCalPage() : openCalPage());
// Going to another page, opening the menu, the bell or logging out closes the calendar page.
// Capture phase: the navigation buttons are redrawn by their own click handlers, so this must run first.
document.addEventListener("click", e => { if (e.target.closest("#mainnav, #subbtn, #bell, #out, #sout")) { closeCalPage(); } }, true);
document.addEventListener("keydown", e => { if (e.key === "Escape") { closeCalPage(); } });
window.addEventListener("resize", fitCalPage);
window.matchMedia("(max-width: 820px)").addEventListener("change", e => { if (!e.matches) { closeCalPage(); } });
