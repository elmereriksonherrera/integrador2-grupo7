"""
Capturas de pantalla REALES del sistema integrado (Front -> API -> MySQL) para el informe,
el manual de usuario y la presentación. Se ejecuta en el workflow "Evidencias de operación".

Variables: FRONT (http://localhost:8080), OUT (carpeta), OPERADOR_EMAIL/PASS, SUPERVISOR_EMAIL/PASS,
ADMIN_EMAIL/PASS, GRAFANA (opcional), PROMETHEUS (opcional), ALERTMANAGER (opcional), FASE (app|operacion)
"""
import os
import sys
from datetime import date, timedelta

from playwright.sync_api import sync_playwright, Page

FRONT = os.environ.get("FRONT", "http://localhost:8080")
OUT = os.environ.get("OUT", "evidencias/capturas")
FASE = os.environ.get("FASE", "app")
os.makedirs(OUT, exist_ok=True)
U = {
    "op": (os.environ["OPERADOR_EMAIL"], os.environ["OPERADOR_PASS"]),
    "sup": (os.environ["SUPERVISOR_EMAIL"], os.environ["SUPERVISOR_PASS"]),
    "adm": (os.environ["ADMIN_EMAIL"], os.environ["ADMIN_PASS"]),
}
errores: list[str] = []
PAGINAS: list = []


def foto(page: Page, nombre: str, full: bool = True):
    page.wait_for_timeout(700)
    page.screenshot(path=f"{OUT}/{nombre}.png", full_page=full)
    print("captura", nombre, flush=True)


def ir(page: Page, ruta: str, esperar: str | None = None):
    page.goto(FRONT + ruta, wait_until="networkidle")
    if esperar:
        page.get_by_text(esperar, exact=False).first.wait_for(timeout=60000)


def login(page: Page, rol: str):
    page.context.clear_cookies()
    page.goto(FRONT + "/login", wait_until="networkidle")
    page.evaluate("localStorage.clear()")
    page.goto(FRONT + "/login", wait_until="networkidle")
    email, pw = U[rol]
    page.fill("#email", email)
    page.fill("#password", pw)
    page.locator("button[type=submit]").click()
    page.wait_for_url("**/dashboard", timeout=90000)
    page.wait_for_load_state("networkidle")


def paso(nombre, fn):
    try:
        fn()
    except Exception as e:  # una captura fallida no detiene las demás
        errores.append(f"{nombre}: {e}")
        print("ERROR", nombre, e, flush=True)
        try:
            for pg in PAGINAS:
                pg.screenshot(path=f"{OUT}/error_{nombre}.png", full_page=True)
        except Exception:
            pass


def fase_app(p):
    b = p.chromium.launch()
    ctx = b.new_context(viewport={"width": 1440, "height": 900}, locale="es-PE", timezone_id="America/Lima")
    page = ctx.new_page()
    PAGINAS.clear(); PAGINAS.append(page)
    page.on("console", lambda m: m.type == "error" and print("console:", m.text, flush=True))

    # --- Login y validaciones
    def login_pantalla():
        page.goto(FRONT + "/login", wait_until="networkidle")
        foto(page, "01_login")
        page.fill("#email", U["op"][0])
        page.fill("#password", "incorrecta-123")
        page.locator("button[type=submit]").click()
        page.get_by_role("alert").first.wait_for(timeout=60000)
        foto(page, "02_login_error")
    paso("login", login_pantalla)

    # --- OPERADOR
    def operador():
        login(page, "op")
        ir(page, "/dashboard")
        foto(page, "03_dashboard_operador")
        ir(page, "/inventario", "EQ-")
        foto(page, "04_inventario_operador")
        ir(page, "/inventario/nuevo", "Acceso restringido")
        foto(page, "05_acceso_restringido_operador")
        ir(page, "/alquileres/nuevo", "Nuevo alquiler")
        page.fill("#cliente", "María Torres Huamán")
        page.fill("#dni", "4567891")
        foto(page, "06_alquiler_dni_invalido")
        page.fill("#dni", "45678912")
        page.locator("#equipo").select_option(index=1)
        hoy = date.today()
        page.fill("#inicio", hoy.isoformat())
        page.fill("#fin", (hoy + timedelta(days=5)).isoformat())
        foto(page, "07_alquiler_formulario")
        page.get_by_role("button", name="Registrar alquiler").click()
        page.get_by_text("registrado", exact=False).first.wait_for(timeout=60000)
        foto(page, "08_alquiler_registrado")
        page.wait_for_url("**/alquileres", timeout=30000)
        page.wait_for_load_state("networkidle")
        foto(page, "09_alquileres_operador")
        ir(page, "/devoluciones")
        foto(page, "10_devoluciones")
        enlaces = page.locator("a[href^='/devoluciones/']")
        if enlaces.count() > 0:
            enlaces.first.click()
            page.wait_for_load_state("networkidle")
            page.get_by_text("Dañado", exact=False).first.click()
            foto(page, "11_devolucion_formulario")
            page.locator("textarea").first.fill("Se entregó con el cable de alimentación pelado.")
            page.locator("button[type=submit]").click()
            page.get_by_text("registrada", exact=False).first.wait_for(timeout=60000)
            foto(page, "12_devolucion_registrada")
        ir(page, "/incidentes", "Reportar un incidente")
        page.fill("#titulo", "No carga la lista de alquileres")
        page.fill("#descripcion", "Desde las 9:00 la pantalla de alquileres se queda cargando y luego muestra un error de conexión.")
        page.locator("#modulo").select_option("Alquileres")
        page.locator("#impacto").select_option("MEDIO")
        page.locator("#urgencia").select_option("ALTA")
        foto(page, "13_incidente_formulario")
        page.get_by_role("button", name="Enviar ticket").click()
        page.get_by_text("registrado con prioridad", exact=False).first.wait_for(timeout=60000)
        foto(page, "14_incidente_registrado_operador")
        ir(page, "/ayuda")
        foto(page, "15_ayuda")
    paso("operador", operador)

    # --- SUPERVISORA
    def supervisora():
        login(page, "sup")
        ir(page, "/dashboard")
        foto(page, "16_dashboard_supervisora")
        ir(page, "/inventario/nuevo", "Registrar equipo")
        page.wait_for_function("document.querySelectorAll('#categoria option').length > 1", timeout=60000)
        page.fill("#nombre", "Cortadora de concreto 14 pulgadas")
        page.locator("#categoria").select_option(index=1)
        page.fill("#tarifa", "110.50")
        foto(page, "17_equipo_formulario")
        page.get_by_role("button", name="Guardar equipo").click()
        page.get_by_text("registrado", exact=False).first.wait_for(timeout=60000)
        foto(page, "18_equipo_registrado")
        page.wait_for_url("**/inventario", timeout=30000)
        page.wait_for_load_state("networkidle")
        foto(page, "19_inventario_supervisora")
        ir(page, "/alquileres")
        foto(page, "20_alquileres_supervisora_dni_completo")
        ir(page, "/incidentes", "Gestión de incidentes")
        page.locator("ul li button").first.click()
        page.get_by_text("Historial", exact=False).first.wait_for(timeout=30000)
        foto(page, "21_incidentes_gestion")
        asign = page.locator("select[id^='asig-']").first
        opcion = asign.locator("option", has_text="SUPERVISOR").first.get_attribute("value")
        asign.select_option(opcion)
        page.get_by_role("button", name="Asignar", exact=True).first.click()
        page.get_by_text("ASIGNADO", exact=False).first.wait_for(timeout=30000)
        btn = page.get_by_role("button", name="Tomar el ticket (En progreso)")
        if btn.count():
            btn.first.click()
            page.get_by_text("EN PROGRESO", exact=False).first.wait_for(timeout=30000)
        page.wait_for_timeout(1000)
        page.locator("textarea[id^='sol-']").first.fill("Se reinició la réplica afectada y se verificó la consulta de alquileres.")
        page.get_by_role("button", name="Marcar como resuelto").first.click()
        page.get_by_text("actualizado", exact=False).first.wait_for(timeout=30000)
        foto(page, "22_incidente_resuelto_sla")
    paso("supervisora", supervisora)

    # --- ADMINISTRADOR
    def admin():
        login(page, "adm")
        ir(page, "/dashboard")
        foto(page, "23_dashboard_admin")
        ir(page, "/seguridad", "Bitácora")
        foto(page, "24_seguridad_bitacora")
        ir(page, "/incidentes", "Gestión de incidentes")
        foto(page, "25_incidentes_admin")
    paso("admin", admin)

    # --- Usabilidad: vista móvil
    def movil():
        m = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, is_mobile=True,
                          locale="es-PE", timezone_id="America/Lima")
        mp = m.new_page()
        login(mp, "op")
        foto(mp, "26_movil_dashboard", full=False)
        mp.get_by_label("Abrir menú").click()
        foto(mp, "27_movil_menu", full=False)
        m.close()
    paso("movil", movil)
    b.close()


def fase_operacion(p):
    """Capturas del entorno de operación: Grafana, Prometheus, Alertmanager e incidentes automáticos."""
    b = p.chromium.launch()
    ctx = b.new_context(viewport={"width": 1600, "height": 1000}, locale="es-PE", timezone_id="America/Lima")
    page = ctx.new_page()
    graf = os.environ.get("GRAFANA")
    prom = os.environ.get("PROMETHEUS")
    am = os.environ.get("ALERTMANAGER")
    if graf:
        def grafana():
            msgs = []
            page.on("console", lambda m: msgs.append(f"{m.type}: {m.text}"))
            import json as _j, urllib.request as _u
            ruta = _j.load(_u.urlopen(f"{graf}/api/dashboards/uid/rentamax"))["meta"]["url"]
            page.goto(f"{graf}{ruta}?orgId=1&from=now-25m&to=now&kiosk", wait_until="networkidle")
            try:
                page.get_by_text("Réplicas activas").first.wait_for(timeout=30000)
            except Exception:
                print("grafana: no aparecio el panel 'Réplicas activas'", flush=True)
            page.wait_for_timeout(10000)
            foto(page, "30_grafana_dashboard")
            page.goto(f"{graf}{ruta}?orgId=1&from=now-25m&to=now", wait_until="networkidle")
            page.wait_for_timeout(12000)
            foto(page, "30b_grafana_dashboard_completo")
            with open(f"{OUT}/grafana-console.txt", "w") as f:
                f.write("\n".join(msgs[-80:]))
        paso("grafana", grafana)
    if prom:
        def prometheus():
            page.goto(f"{prom}/alerts", wait_until="networkidle")
            page.wait_for_timeout(2000)
            foto(page, "31_prometheus_alertas")
            import urllib.parse as up
            consultas = [
                ("35_prometheus_rps_por_replica", 'sum by (instance) (rate(http_server_requests_seconds_count{job="rentamax-api",uri!~"/actuator.*"}[1m])) * 60'),
                ("36_prometheus_latencia_p95", 'histogram_quantile(0.95, sum by (le, instance) (rate(http_server_requests_seconds_bucket{job="rentamax-api",uri!~"/actuator.*"}[1m])))'),
                ("37_prometheus_replicas_up", 'up{job="rentamax-api"}'),
                ("38_prometheus_cpu", 'process_cpu_usage{job="rentamax-api"}'),
            ]
            for nombre, q in consultas:
                url = f"{prom}/graph?g0.expr={up.quote(q)}&g0.tab=0&g0.range_input=30m"
                page.goto(url, wait_until="networkidle")
                page.wait_for_timeout(3000)
                foto(page, nombre, full=False)
            page.goto(f"{prom}/targets", wait_until="networkidle")
            page.wait_for_timeout(2000)
            foto(page, "32_prometheus_targets")
        paso("prometheus", prometheus)
    if am:
        def alertmanager():
            page.goto(f"{am}/#/alerts", wait_until="networkidle")
            page.wait_for_timeout(2000)
            foto(page, "33_alertmanager")
        paso("alertmanager", alertmanager)

    def incidentes_auto():
        login(page, "adm")
        ir(page, "/incidentes", "Gestión de incidentes")
        page.get_by_role("button", name="Todos").click()
        page.wait_for_timeout(1000)
        auto = page.locator("li button", has_text="[Alerta]")
        if auto.count():
            auto.first.click()
            page.get_by_text("Historial", exact=False).first.wait_for(timeout=30000)
        foto(page, "34_incidente_automatico_monitoreo")
    paso("incidentes_auto", incidentes_auto)
    b.close()


with sync_playwright() as p:
    fase_app(p) if FASE == "app" else fase_operacion(p)

if errores:
    with open(f"{OUT}/errores-{FASE}.txt", "w") as f:
        f.write("\n".join(errores))
    print("\n".join(errores))
    sys.exit(1 if os.environ.get("ESTRICTO") else 0)
