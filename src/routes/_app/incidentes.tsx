import { useEffect, useMemo, useState, type FormEvent } from "react";
import { createFileRoute } from "@tanstack/react-router";
import { Activity, Bot, Clock, LifeBuoy, UserRound } from "lucide-react";
import { AppShell } from "@/components/AppShell";
import { RequireRole } from "@/components/RequireRole";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input, SelectInput, Textarea } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { can } from "@/lib/rentamax/security";
import { useRentaStore, type Ticket, type TicketInput } from "@/lib/rentamax/store";
import { cn } from "@/lib/utils";

export const Route = createFileRoute("/_app/incidentes")({
  component: () => (
    <RequireRole permission="incidentes">
      <IncidentesPage />
    </RequireRole>
  ),
});

const MODULOS = ["Login", "Inventario", "Alquileres", "Devoluciones", "Dashboard", "Infraestructura", "Otro"];

/** Matriz impacto x urgencia (Sesión 27). Solo es una vista previa: la prioridad real la calcula el servidor. */
const MATRIZ: Record<string, Ticket["prioridad"]> = {
  "ALTO/ALTA": "P1",
  "ALTO/MEDIA": "P2",
  "MEDIO/ALTA": "P2",
  "ALTO/BAJA": "P3",
  "MEDIO/MEDIA": "P3",
  "BAJO/ALTA": "P3",
  "MEDIO/BAJA": "P4",
  "BAJO/MEDIA": "P4",
  "BAJO/BAJA": "P4",
};

const SLA_TEXTO: Record<Ticket["prioridad"], string> = {
  P1: "Crítico · respuesta 15 min · solución 4 h · escala a N3",
  P2: "Alto · respuesta 1 h · solución 8 h · escala a N2",
  P3: "Medio · respuesta 4 h · solución 24 h · N1",
  P4: "Bajo · respuesta 8 h · solución 72 h · N1",
};

const PRIORIDAD_TONO: Record<Ticket["prioridad"], "danger" | "warning" | "info" | "muted"> = {
  P1: "danger",
  P2: "warning",
  P3: "info",
  P4: "muted",
};

const ESTADO_TONO: Record<Ticket["estado"], "danger" | "warning" | "success" | "muted"> = {
  ABIERTO: "danger",
  EN_PROGRESO: "warning",
  RESUELTO: "success",
  CERRADO: "muted",
};

function fecha(iso: string | null) {
  return iso ? iso.replace("T", " ").slice(0, 16) : "—";
}

function SlaBadge({ ok, label }: { ok: boolean | null; label: string }) {
  if (ok === null) return <Badge tone="info">{label}: en plazo</Badge>;
  return ok ? <Badge tone="success">{label}: cumplido</Badge> : <Badge tone="danger">{label}: vencido</Badge>;
}

function IncidentesPage() {
  const session = useRentaStore((s) => s.session);
  const incidentes = useRentaStore((s) => s.incidentes);
  const refreshIncidentes = useRentaStore((s) => s.refreshIncidentes);
  const gestor = can(session?.rol, "incidentes_gestion");
  const [selected, setSelected] = useState<number | null>(null);
  const [filtro, setFiltro] = useState<"abiertos" | "todos">("abiertos");
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    void refreshIncidentes().finally(() => setLoading(false));
    // Actualización periódica: los tickets automáticos del monitoreo aparecen sin recargar.
    const id = window.setInterval(() => void refreshIncidentes(), 30_000);
    return () => window.clearInterval(id);
  }, [refreshIncidentes]);

  const lista = useMemo(
    () =>
      filtro === "abiertos"
        ? incidentes.filter((t) => t.estado !== "CERRADO")
        : incidentes,
    [incidentes, filtro],
  );

  const kpi = useMemo(() => {
    const abiertos = incidentes.filter((t) => t.estado === "ABIERTO" || t.estado === "EN_PROGRESO");
    const juzgados = incidentes.filter((t) => t.slaResolucionCumplido !== null);
    const cumplidos = juzgados.filter((t) => t.slaResolucionCumplido).length;
    const resueltos = incidentes.filter((t) => t.minutosResolucion !== null);
    const mttr = resueltos.length
      ? Math.round(resueltos.reduce((acc, t) => acc + (t.minutosResolucion ?? 0), 0) / resueltos.length)
      : null;
    return {
      abiertos: abiertos.length,
      p1: abiertos.filter((t) => t.prioridad === "P1").length,
      automaticos: incidentes.filter((t) => t.origen === "MONITOREO").length,
      sla: juzgados.length ? Math.round((cumplidos / juzgados.length) * 100) : null,
      mttr,
    };
  }, [incidentes]);

  return (
    <AppShell title={gestor ? "Gestión de incidentes" : "Mesa de ayuda"}>
      {gestor ? (
        <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
          <Kpi icon={LifeBuoy} label="Abiertos" value={kpi.abiertos} tone={kpi.abiertos ? "warning" : "success"} />
          <Kpi icon={Activity} label="P1 abiertos" value={kpi.p1} tone={kpi.p1 ? "danger" : "success"} />
          <Kpi icon={Bot} label="Creados por monitoreo" value={kpi.automaticos} tone="info" />
          <Kpi icon={Clock} label="SLA de solución cumplido" value={kpi.sla === null ? "—" : `${kpi.sla}%`} tone="success" />
          <Kpi icon={Clock} label="MTTR (min)" value={kpi.mttr ?? "—"} tone="info" />
        </div>
      ) : null}

      <div className="grid gap-5 xl:grid-cols-[1fr_1.35fr]">
        <NuevoTicket onCreated={(id) => setSelected(id)} />

        <section className="rounded-[18px] bg-surface p-4 shadow-card sm:p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="font-display text-lg font-bold text-ink">
              {gestor ? "Tickets de la empresa" : "Mis tickets"}
            </h2>
            <div className="flex gap-1 rounded-[10px] bg-canvas p-1 text-sm">
              {(["abiertos", "todos"] as const).map((f) => (
                <button
                  key={f}
                  type="button"
                  onClick={() => setFiltro(f)}
                  className={cn(
                    "rounded-[8px] px-3 py-1.5 font-semibold",
                    filtro === f ? "bg-surface text-ink shadow-card" : "text-muted",
                  )}
                >
                  {f === "abiertos" ? "Pendientes" : "Todos"}
                </button>
              ))}
            </div>
          </div>
          {loading && incidentes.length === 0 ? (
            <p className="py-8 text-center text-sm text-muted">Cargando tickets…</p>
          ) : lista.length === 0 ? (
            <p className="py-8 text-center text-sm text-muted">No hay tickets en esta vista.</p>
          ) : (
            <ul className="mt-3 divide-y divide-line">
              {lista.map((t) => (
                <li key={t.id}>
                  <button
                    type="button"
                    onClick={() => setSelected(selected === t.id ? null : t.id)}
                    className={cn(
                      "flex w-full flex-col gap-1.5 rounded-[10px] px-2 py-3 text-left hover:bg-canvas",
                      selected === t.id && "bg-canvas",
                    )}
                  >
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-[12px] font-bold text-ink-soft">{t.codigo}</span>
                      <Badge tone={PRIORIDAD_TONO[t.prioridad]}>{t.prioridad}</Badge>
                      <Badge tone={ESTADO_TONO[t.estado]}>{t.estadoNombre}</Badge>
                      {t.origen === "MONITOREO" ? (
                        <Badge tone="navy">
                          <Bot className="mr-1 size-3" /> Monitoreo
                        </Badge>
                      ) : null}
                    </div>
                    <p className="text-sm font-semibold text-ink">{t.titulo}</p>
                    <p className="text-[12px] text-muted">
                      {t.modulo} · {fecha(t.creadoEn)} · {t.asignadoA ? `Asignado a ${t.asignadoA}` : "Sin asignar"}
                    </p>
                  </button>
                  {selected === t.id ? <DetalleTicket id={t.id} gestor={gestor} /> : null}
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </AppShell>
  );
}

function Kpi({
  icon: Icon,
  label,
  value,
  tone,
}: {
  icon: typeof LifeBuoy;
  label: string;
  value: string | number;
  tone: "success" | "warning" | "danger" | "info";
}) {
  return (
    <article className="rounded-[16px] bg-surface p-4 shadow-card">
      <p className="flex items-center gap-1.5 text-[12px] font-semibold tracking-wide text-muted uppercase">
        <Icon className="size-3.5" /> {label}
      </p>
      <p
        className={cn(
          "mt-1 font-display text-2xl font-extrabold tabular-nums",
          tone === "danger" && "text-danger",
          tone === "warning" && "text-warning",
          tone === "success" && "text-success",
          tone === "info" && "text-info",
        )}
      >
        {value}
      </p>
    </article>
  );
}

function NuevoTicket({ onCreated }: { onCreated: (id: number) => void }) {
  const addIncidente = useRentaStore((s) => s.addIncidente);
  const incidentes = useRentaStore((s) => s.incidentes);
  const [form, setForm] = useState<TicketInput>({
    titulo: "",
    descripcion: "",
    modulo: "",
    impacto: "MEDIO",
    urgencia: "MEDIA",
  });
  const [error, setError] = useState<string | null>(null);
  const [ok, setOk] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const preview = MATRIZ[`${form.impacto}/${form.urgencia}`];

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    if (saving) return;
    setError(null);
    setOk(null);
    if (!form.modulo) {
      setError("Seleccione el módulo afectado.");
      return;
    }
    setSaving(true);
    const r = await addIncidente(form);
    setSaving(false);
    if (!r.ok) {
      setError(r.error);
      return;
    }
    setOk(r.message);
    setForm({ titulo: "", descripcion: "", modulo: "", impacto: "MEDIO", urgencia: "MEDIA" });
    const nuevo = useRentaStore.getState().incidentes[0];
    if (nuevo && nuevo.id !== incidentes[0]?.id) onCreated(nuevo.id);
  }

  return (
    <form onSubmit={onSubmit} className="h-fit rounded-[18px] bg-surface p-5 shadow-card sm:p-6">
      <h2 className="font-display text-lg font-bold text-ink">Reportar un incidente</h2>
      <p className="mt-1 text-sm text-muted">
        Use este formulario cuando algo del sistema no funcione (error, lentitud, datos que no cargan). Para
        pedir un acceso o información use una solicitud, no un incidente.
      </p>
      {error ? (
        <div role="alert" className="mt-4 rounded-[12px] bg-danger-soft px-3.5 py-3 text-sm font-medium text-danger">
          {error}
        </div>
      ) : null}
      {ok ? (
        <div className="mt-4 rounded-[12px] bg-success-soft px-3.5 py-3 text-sm font-medium text-success">{ok}</div>
      ) : null}
      <div className="mt-5 grid gap-4 sm:grid-cols-2">
        <div className="sm:col-span-2">
          <Label htmlFor="titulo">Título</Label>
          <Input
            id="titulo"
            className="mt-1.5"
            maxLength={120}
            value={form.titulo}
            onChange={(e) => setForm({ ...form, titulo: e.target.value })}
            placeholder="Ej. Error 500 al registrar un alquiler"
            required
          />
        </div>
        <div className="sm:col-span-2">
          <Label htmlFor="descripcion">¿Qué pasó?</Label>
          <Textarea
            id="descripcion"
            className="mt-1.5"
            rows={4}
            maxLength={1000}
            value={form.descripcion}
            onChange={(e) => setForm({ ...form, descripcion: e.target.value })}
            placeholder="Qué estaba haciendo, qué mensaje apareció y desde qué hora ocurre."
            required
          />
        </div>
        <div className="sm:col-span-2">
          <Label htmlFor="modulo">Módulo afectado</Label>
          <SelectInput
            id="modulo"
            className="mt-1.5"
            value={form.modulo}
            onChange={(e) => setForm({ ...form, modulo: e.target.value })}
            required
          >
            <option value="">Seleccione…</option>
            {MODULOS.map((m) => (
              <option key={m} value={m}>
                {m}
              </option>
            ))}
          </SelectInput>
        </div>
        <div>
          <Label htmlFor="impacto">Impacto (a cuántos afecta)</Label>
          <SelectInput
            id="impacto"
            className="mt-1.5"
            value={form.impacto}
            onChange={(e) => setForm({ ...form, impacto: e.target.value as TicketInput["impacto"] })}
          >
            <option value="ALTO">Alto · toda la empresa</option>
            <option value="MEDIO">Medio · un área o varios usuarios</option>
            <option value="BAJO">Bajo · solo a mí</option>
          </SelectInput>
        </div>
        <div>
          <Label htmlFor="urgencia">Urgencia (qué tan rápido)</Label>
          <SelectInput
            id="urgencia"
            className="mt-1.5"
            value={form.urgencia}
            onChange={(e) => setForm({ ...form, urgencia: e.target.value as TicketInput["urgencia"] })}
          >
            <option value="ALTA">Alta · no puedo trabajar</option>
            <option value="MEDIA">Media · trabajo con dificultad</option>
            <option value="BAJA">Baja · puede esperar</option>
          </SelectInput>
        </div>
      </div>
      <div className="mt-4 rounded-[12px] bg-canvas px-3.5 py-3 text-sm">
        <span className="font-semibold text-ink">Prioridad estimada: </span>
        <Badge tone={PRIORIDAD_TONO[preview]}>{preview}</Badge>
        <span className="mt-1 block text-[12px] text-muted">{SLA_TEXTO[preview]}</span>
      </div>
      <div className="mt-5 flex justify-end">
        <Button type="submit" disabled={saving}>
          {saving ? "Enviando…" : "Enviar ticket"}
        </Button>
      </div>
    </form>
  );
}

function DetalleTicket({ id, gestor }: { id: number; gestor: boolean }) {
  const getIncidente = useRentaStore((s) => s.getIncidente);
  const updateIncidente = useRentaStore((s) => s.updateIncidente);
  const soporte = useRentaStore((s) => s.soporte);
  const resumen = useRentaStore((s) => s.incidentes.find((t) => t.id === id));
  const [ticket, setTicket] = useState<Ticket | null>(null);
  const [asignado, setAsignado] = useState("");
  const [solucion, setSolucion] = useState("");
  const [comentario, setComentario] = useState("");
  const [msg, setMsg] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let vivo = true;
    void getIncidente(id).then((t) => {
      if (!vivo || !t) return;
      setTicket(t);
      setAsignado(t.asignadoAId ? String(t.asignadoAId) : "");
      setSolucion(t.solucion ?? "");
    });
    return () => {
      vivo = false;
    };
  }, [id, getIncidente, resumen?.estado, resumen?.asignadoA]);

  async function aplicar(update: Parameters<typeof updateIncidente>[1]) {
    setBusy(true);
    setMsg(null);
    const r = await updateIncidente(id, update);
    setBusy(false);
    setMsg(r.ok ? { ok: true, text: r.message } : { ok: false, text: r.error });
    if (r.ok) setComentario("");
  }

  if (!ticket) {
    return <p className="px-2 pb-4 text-sm text-muted">Cargando detalle…</p>;
  }

  const estado = ticket.estado;

  return (
    <div className="mx-2 mb-4 rounded-[14px] border border-line bg-canvas/60 p-4 text-sm">
      <p className="whitespace-pre-line text-ink">{ticket.descripcion}</p>
      <div className="mt-3 flex flex-wrap gap-2">
        <Badge tone="navy">
          Impacto {ticket.impacto} · Urgencia {ticket.urgencia}
        </Badge>
        <Badge tone="navy">Nivel {ticket.nivelSoporte}</Badge>
        <SlaBadge ok={ticket.slaRespuestaCumplido} label="SLA respuesta" />
        <SlaBadge ok={ticket.slaResolucionCumplido} label="SLA solución" />
      </div>
      <dl className="mt-3 grid gap-2 text-[13px] sm:grid-cols-2">
        <div>
          <dt className="text-muted">Reportado por</dt>
          <dd className="flex items-center gap-1 font-medium">
            {ticket.origen === "MONITOREO" ? <Bot className="size-3.5" /> : <UserRound className="size-3.5" />}
            {ticket.reportadoPor}
          </dd>
        </div>
        <div>
          <dt className="text-muted">Responder antes de / resolver antes de</dt>
          <dd className="font-medium tabular-nums">
            {fecha(ticket.venceRespuesta)} / {fecha(ticket.venceResolucion)}
          </dd>
        </div>
        {ticket.solucion ? (
          <div className="sm:col-span-2">
            <dt className="text-muted">Solución</dt>
            <dd className="font-medium">{ticket.solucion}</dd>
          </div>
        ) : null}
      </dl>

      <h3 className="mt-4 text-[12px] font-bold tracking-wide text-muted uppercase">Historial</h3>
      <ol className="mt-2 space-y-2 border-l-2 border-line pl-3">
        {ticket.historial.map((h, i) => (
          <li key={i}>
            <p className="text-[12px] tabular-nums text-muted">
              {fecha(h.fecha)} · {h.actor}
            </p>
            <p className="font-semibold text-ink">
              {h.accion.replaceAll("_", " ")}
              {h.detalle ? <span className="font-normal text-ink-soft"> — {h.detalle}</span> : null}
            </p>
          </li>
        ))}
      </ol>

      {msg ? (
        <div
          role={msg.ok ? undefined : "alert"}
          className={cn(
            "mt-4 rounded-[10px] px-3 py-2 font-medium",
            msg.ok ? "bg-success-soft text-success" : "bg-danger-soft text-danger",
          )}
        >
          {msg.text}
        </div>
      ) : null}

      {gestor && estado !== "CERRADO" ? (
        <div className="mt-4 grid gap-3 border-t border-line pt-4">
          <div className="grid gap-2 sm:grid-cols-[1fr_auto] sm:items-end">
            <div>
              <Label htmlFor={`asig-${id}`}>Asignar a (soporte)</Label>
              <SelectInput
                id={`asig-${id}`}
                className="mt-1.5"
                value={asignado}
                onChange={(e) => setAsignado(e.target.value)}
              >
                <option value="">Seleccione…</option>
                {soporte.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.nombre} · {u.rol}
                  </option>
                ))}
              </SelectInput>
            </div>
            <Button
              type="button"
              variant="outline"
              disabled={busy || !asignado || Number(asignado) === ticket.asignadoAId}
              onClick={() => void aplicar({ asignadoAId: Number(asignado) })}
            >
              Asignar
            </Button>
          </div>
          {estado === "ABIERTO" ? (
            <Button type="button" variant="outline" disabled={busy} onClick={() => void aplicar({ estado: "EN_PROGRESO" })}>
              Tomar el ticket (En progreso)
            </Button>
          ) : null}
          {estado === "ABIERTO" || estado === "EN_PROGRESO" ? (
            <div>
              <Label htmlFor={`sol-${id}`}>Solución aplicada</Label>
              <Textarea
                id={`sol-${id}`}
                className="mt-1.5"
                rows={3}
                maxLength={1000}
                value={solucion}
                onChange={(e) => setSolucion(e.target.value)}
                placeholder="Causa encontrada y qué se hizo (parche, rollback, reinicio, workaround)…"
              />
              <Button
                type="button"
                className="mt-2"
                disabled={busy || solucion.trim().length < 5}
                onClick={() => void aplicar({ estado: "RESUELTO", solucion })}
              >
                Marcar como resuelto
              </Button>
            </div>
          ) : null}
          <div className="grid gap-2 sm:grid-cols-[1fr_auto] sm:items-end">
            <div>
              <Label htmlFor={`com-${id}`}>Comentario de seguimiento</Label>
              <Input
                id={`com-${id}`}
                className="mt-1.5"
                maxLength={500}
                value={comentario}
                onChange={(e) => setComentario(e.target.value)}
              />
            </div>
            <Button
              type="button"
              variant="outline"
              disabled={busy || comentario.trim().length < 3}
              onClick={() => void aplicar({ comentario })}
            >
              Comentar
            </Button>
          </div>
        </div>
      ) : null}

      {estado === "RESUELTO" ? (
        <div className="mt-4 flex flex-wrap gap-2 border-t border-line pt-4">
          <Button type="button" disabled={busy} onClick={() => void aplicar({ estado: "CERRADO" })}>
            Confirmar solución y cerrar
          </Button>
          <Button type="button" variant="outline" disabled={busy} onClick={() => void aplicar({ estado: "EN_PROGRESO" })}>
            No está resuelto, reabrir
          </Button>
        </div>
      ) : null}
    </div>
  );
}
