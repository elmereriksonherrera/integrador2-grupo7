import { create } from "zustand";
import { persist } from "zustand/middleware";
import type { Rol } from "@/lib/rentamax/security";
import {
  ApiError,
  apiCall,
  apiLogin,
  nameFromEmail,
  type ApiAlquiler,
  type ApiCategoria,
  type ApiEquipo,
  type ApiTicket,
  type ApiUsuario,
} from "@/lib/rentamax/api";
import {
  AUDIT_LIMIT,
  LOGIN_LOCK_MS,
  LOGIN_MAX_FAILS,
  can,
  remainingLockMs,
  sanitizeName,
  sanitizeText,
  sessionExpired,
} from "@/lib/rentamax/security";

export type { Rol };
/** Nombre de la categoria tal como esta en la tabla "categoria" de MySQL. */
export type Categoria = string;
export type EquipoEstado = "disponible" | "alquilado" | "mantenimiento" | "baja";
export type CondicionDevolucion = "bueno" | "danado" | "perdido";
export type AlquilerEstado = "activo" | "cerrado";
export type AuditKind =
  | "login_ok"
  | "login_fail"
  | "login_lock"
  | "logout"
  | "session_expired"
  | "acceso_denegado"
  | "equipo_alta"
  | "alquiler_alta"
  | "devolucion"
  | "incidente_alta"
  | "incidente_gestion";

export type Session = {
  email: string;
  nombre: string;
  rol: Rol;
  /** JWT firmado por el backend (se envia como "Authorization: Bearer <token>"). */
  token: string;
  /** Instante (ms) en que vence el JWT segun el servidor. */
  expiresAt: number;
  issuedAt: number;
  lastSeen: number;
};

export type Equipo = {
  id: string;
  codigo: string;
  nombre: string;
  categoria: Categoria;
  tarifaDia: number;
  estado: EquipoEstado;
  registradoEn: string;
  mantenimientoDesde?: string;
  categoriaId: number;
};

export type Alquiler = {
  id: string;
  codigo: string;
  equipoId: string;
  clienteNombre: string;
  clienteDni: string;
  inicio: string;
  fin: string;
  estado: AlquilerEstado;
  creadoEn: string;
  devueltoEn?: string;
  condicion?: CondicionDevolucion;
  observaciones?: string;
  total: number;
  dias: number;
  mora?: number;
  registradoPor?: string;
};

export type Ticket = ApiTicket;
export type UsuarioSoporte = ApiUsuario;

export type AuditEvent = {
  id: string;
  at: string;
  kind: AuditKind;
  actor: string;
  rol?: Rol;
  detail: string;
};

export function todayIso(d = new Date()) {
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, "0");
  const day = String(d.getDate()).padStart(2, "0");
  return `${y}-${m}-${day}`;
}

function isoDayDiff(later: string, earlier: string) {
  const [ly, lm, ld] = later.split("-").map(Number);
  const [ey, em, ed] = earlier.split("-").map(Number);
  return Math.round(
    (Date.UTC(ly, lm - 1, ld) - Date.UTC(ey, em - 1, ed)) / 86_400_000,
  );
}

export function rentalStatus(
  alquiler: Alquiler,
  today = todayIso(),
): "activo" | "atrasado" | "cerrado" {
  if (alquiler.estado === "cerrado") return "cerrado";
  if (alquiler.fin < today) return "atrasado";
  return "activo";
}

export function daysBetween(inicio: string, fin: string) {
  return Math.max(1, isoDayDiff(fin, inicio));
}

export function daysLate(fin: string, today = todayIso()) {
  if (fin >= today) return 0;
  return isoDayDiff(today, fin);
}

export function datesOverlap(
  aStart: string,
  aEnd: string,
  bStart: string,
  bEnd: string,
) {
  return aStart <= bEnd && bStart <= aEnd;
}

function nowStamp() {
  return new Date().toISOString();
}

// ---------------------------------------------------------------------------------------------
// Conversión de la respuesta del API (MySQL) al modelo que usan las pantallas.
// ---------------------------------------------------------------------------------------------

function toEquipo(e: ApiEquipo): Equipo {
  return {
    id: String(e.id),
    codigo: e.codigo,
    nombre: e.nombre,
    categoria: e.categoria,
    categoriaId: e.categoriaId,
    tarifaDia: Number(e.tarifaDia),
    estado: e.estado.toLowerCase() as EquipoEstado,
    registradoEn: e.registradoEn,
    mantenimientoDesde: e.mantenimientoDesde ?? undefined,
  };
}

function toAlquiler(a: ApiAlquiler): Alquiler {
  const cerrado = a.estado === "DEVUELTO" || a.estado === "CANCELADO";
  return {
    id: String(a.id),
    codigo: a.codigo,
    equipoId: String(a.equipoId),
    clienteNombre: a.clienteNombre,
    clienteDni: a.clienteDni,
    inicio: a.inicio,
    fin: a.fin,
    estado: cerrado ? "cerrado" : "activo",
    creadoEn: a.creadoEn?.slice(0, 10) ?? a.inicio,
    devueltoEn: a.devueltoEn ?? undefined,
    condicion: a.condicion ? (a.condicion.toLowerCase() as CondicionDevolucion) : undefined,
    observaciones: a.observaciones ?? undefined,
    total: Number(a.total),
    dias: a.dias,
    mora: a.mora == null ? undefined : Number(a.mora),
    registradoPor: a.registradoPor,
  };
}

export type LoginResult =
  | { ok: true; session: Session }
  | { ok: false; error: string };
export type MutateResult = { ok: true; message: string } | { ok: false; error: string };

type LockState = { fails: number; until: number };

export type TicketInput = {
  titulo: string;
  descripcion: string;
  modulo: string;
  impacto: "ALTO" | "MEDIO" | "BAJO";
  urgencia: "ALTA" | "MEDIA" | "BAJA";
};

export type TicketUpdate = {
  estado?: Ticket["estado"];
  asignadoAId?: number;
  solucion?: string;
  comentario?: string;
};

type Store = {
  hydrated: boolean;
  session: Session | null;
  /** Datos traídos del API (no se guardan en el navegador). */
  equipos: Equipo[];
  alquileres: Alquiler[];
  categorias: ApiCategoria[];
  incidentes: Ticket[];
  soporte: UsuarioSoporte[];
  syncing: boolean;
  syncError: string | null;
  lastSync: number | null;
  audit: AuditEvent[];
  lockouts: Record<string, LockState>;
  notice: string | null;
  setHydrated: () => void;
  login: (email: string, password: string) => Promise<LoginResult>;
  logout: (reason?: string) => void;
  touchSession: () => void;
  expireIfNeeded: () => boolean;
  refresh: () => Promise<void>;
  refreshIncidentes: () => Promise<void>;
  addEquipo: (input: {
    nombre: string;
    categoriaId: number;
    tarifaDia: number;
  }) => Promise<MutateResult>;
  addAlquiler: (input: {
    equipoId: string;
    clienteNombre: string;
    clienteDni: string;
    inicio: string;
    fin: string;
  }) => Promise<MutateResult>;
  devolver: (input: {
    alquilerId: string;
    condicion: CondicionDevolucion;
    observaciones: string;
  }) => Promise<MutateResult>;
  addIncidente: (input: TicketInput) => Promise<MutateResult>;
  updateIncidente: (id: number, input: TicketUpdate) => Promise<MutateResult>;
  getIncidente: (id: number) => Promise<Ticket | null>;
  deny: (detail: string) => void;
  clearNotice: () => void;
};

function initialData() {
  return {
    session: null as Session | null,
    equipos: [] as Equipo[],
    alquileres: [] as Alquiler[],
    categorias: [] as ApiCategoria[],
    incidentes: [] as Ticket[],
    soporte: [] as UsuarioSoporte[],
    syncing: false,
    syncError: null as string | null,
    lastSync: null as number | null,
    audit: [] as AuditEvent[],
    lockouts: {} as Record<string, LockState>,
    notice: null as string | null,
  };
}

function pushAudit(
  audit: AuditEvent[],
  event: Omit<AuditEvent, "id" | "at">,
): AuditEvent[] {
  const next: AuditEvent = {
    id: `aud-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    at: nowStamp(),
    ...event,
  };
  return [next, ...audit].slice(0, AUDIT_LIMIT);
}

function errorText(err: unknown, fallback: string) {
  return err instanceof ApiError ? err.message : fallback;
}

export const useRentaStore = create<Store>()(
  persist(
    (set, get) => {
      /** Si el API responde 401 (token vencido o revocado), se cierra la sesión del navegador. */
      function handleAuthError(err: unknown) {
        if (err instanceof ApiError && err.status === 401 && get().session) {
          get().logout("Su sesión venció en el servidor. Vuelva a iniciar sesión.");
          return true;
        }
        return false;
      }

      function token() {
        const t = get().session?.token;
        if (!t) throw new ApiError(401, "Inicie sesión.");
        return t;
      }

      return {
        hydrated: false,
        ...initialData(),
        setHydrated: () => set({ hydrated: true }),
        deny: (detail) => {
          const session = get().session;
          set({
            notice: detail,
            audit: pushAudit(get().audit, {
              kind: "acceso_denegado",
              actor: session?.email ?? "anónimo",
              rol: session?.rol,
              detail,
            }),
          });
        },
        clearNotice: () => set({ notice: null }),
        expireIfNeeded: () => {
          const session = get().session;
          if (!session || !session.issuedAt || !session.lastSeen || !session.expiresAt) {
            if (session) set({ session: null });
            return Boolean(session);
          }
          const why = sessionExpired(
            session.issuedAt,
            session.lastSeen,
            Date.now(),
            session.expiresAt,
          );
          if (!why) return false;
          set({
            session: null,
            equipos: [],
            alquileres: [],
            incidentes: [],
            notice: `Sesión cerrada por ${why}. Vuelva a iniciar sesión.`,
            audit: pushAudit(get().audit, {
              kind: "session_expired",
              actor: session.email,
              rol: session.rol,
              detail: `Caducidad por ${why}`,
            }),
          });
          return true;
        },
        touchSession: () => {
          const session = get().session;
          if (!session) return;
          if (
            sessionExpired(session.issuedAt, session.lastSeen, Date.now(), session.expiresAt)
          ) {
            get().expireIfNeeded();
            return;
          }
          set({ session: { ...session, lastSeen: Date.now() } });
        },
        login: async (email, password) => {
          const key = email.trim().toLowerCase();
          const lock = get().lockouts[key];
          const wait = lock ? remainingLockMs(lock.until) : 0;
          if (wait > 0) {
            const mins = Math.ceil(wait / 1000);
            set({
              audit: pushAudit(get().audit, {
                kind: "login_lock",
                actor: key || "vacío",
                detail: `Intento con cuenta bloqueada (${mins}s restantes)`,
              }),
            });
            return {
              ok: false,
              error: `Cuenta bloqueada por intentos fallidos. Espere ${mins} segundos.`,
            };
          }
          if (!key || !password) {
            return { ok: false, error: "Ingrese correo y contraseña." };
          }
          // La contraseña viaja por HTTPS al backend, que la compara contra el hash BCrypt
          // guardado en MySQL. El front no conoce ni guarda ninguna contraseña.
          let auth;
          try {
            auth = await apiLogin(key, password);
          } catch (err) {
            const status = err instanceof ApiError ? err.status : 0;
            const message =
              err instanceof ApiError
                ? err.message
                : "No se pudo iniciar sesión. Intente de nuevo.";
            if (status !== 401) {
              return { ok: false, error: message };
            }
            const fails = (lock?.fails ?? 0) + 1;
            const until = fails >= LOGIN_MAX_FAILS ? Date.now() + LOGIN_LOCK_MS : 0;
            set({
              lockouts: { ...get().lockouts, [key]: { fails, until } },
              audit: pushAudit(get().audit, {
                kind: until ? "login_lock" : "login_fail",
                actor: key,
                detail: until
                  ? "Cuenta bloqueada 2 minutos tras 5 intentos"
                  : `Credencial inválida (${fails}/${LOGIN_MAX_FAILS})`,
              }),
            });
            if (until) {
              return {
                ok: false,
                error:
                  "Cuenta bloqueada 2 minutos por intentos fallidos. Es una defensa ante fuerza bruta.",
              };
            }
            return { ok: false, error: message };
          }
          const now = Date.now();
          const session: Session = {
            email: auth.email,
            nombre: nameFromEmail(auth.email),
            rol: auth.rol,
            token: auth.token,
            expiresAt: auth.expiresAt,
            issuedAt: now,
            lastSeen: now,
          };
          const { [key]: _drop, ...restLocks } = get().lockouts;
          set({
            session,
            lockouts: restLocks,
            notice: null,
            audit: pushAudit(get().audit, {
              kind: "login_ok",
              actor: session.email,
              rol: session.rol,
              detail: `Inicio de sesión (${session.rol}) · JWT emitido por el servidor`,
            }),
          });
          void get().refresh();
          return { ok: true, session };
        },
        logout: (reason) => {
          const session = get().session;
          set({
            session: null,
            equipos: [],
            alquileres: [],
            incidentes: [],
            soporte: [],
            lastSync: null,
            notice: reason ?? null,
            audit: session
              ? pushAudit(get().audit, {
                  kind: "logout",
                  actor: session.email,
                  rol: session.rol,
                  detail: reason ?? "Cierre de sesión",
                })
              : get().audit,
          });
        },
        refresh: async () => {
          if (!get().session) return;
          set({ syncing: true, syncError: null });
          try {
            const t = token();
            const [equipos, alquileres, categorias] = await Promise.all([
              apiCall<ApiEquipo[]>("/api/equipos", t),
              apiCall<ApiAlquiler[]>("/api/alquileres", t),
              apiCall<ApiCategoria[]>("/api/categorias", t),
            ]);
            set({
              equipos: equipos.map(toEquipo),
              alquileres: alquileres.map(toAlquiler),
              categorias: [...categorias].sort((a, b) => a.nombre.localeCompare(b.nombre)),
              syncing: false,
              lastSync: Date.now(),
            });
          } catch (err) {
            if (handleAuthError(err)) return;
            set({
              syncing: false,
              syncError: errorText(err, "No se pudieron cargar los datos del servidor."),
            });
          }
        },
        refreshIncidentes: async () => {
          const session = get().session;
          if (!session) return;
          try {
            const t = token();
            const incidentes = await apiCall<Ticket[]>("/api/incidentes", t);
            set({ incidentes });
            if (can(session.rol, "incidentes_gestion") && get().soporte.length === 0) {
              const soporte = await apiCall<UsuarioSoporte[]>("/api/incidentes/soporte", t);
              set({ soporte });
            }
          } catch (err) {
            if (handleAuthError(err)) return;
            set({ syncError: errorText(err, "No se pudieron cargar los incidentes.") });
          }
        },
        addEquipo: async ({ nombre, categoriaId, tarifaDia }) => {
          const session = get().session;
          if (!can(session?.rol, "inventario_alta")) {
            get().deny("Alta de equipo denegada: se requiere Supervisora o Administrador.");
            return {
              ok: false,
              error: "No tiene permiso para registrar equipos. Use una cuenta de Supervisora o Administrador.",
            };
          }
          const trimmed = sanitizeName(nombre);
          if (!trimmed) return { ok: false, error: "El nombre es obligatorio." };
          if (!categoriaId) return { ok: false, error: "Seleccione una categoría." };
          if (!Number.isFinite(tarifaDia) || tarifaDia <= 0) {
            return { ok: false, error: "La tarifa diaria debe ser mayor a 0." };
          }
          if (tarifaDia > 9999) {
            return { ok: false, error: "La tarifa diaria excede el máximo permitido." };
          }
          try {
            const creado = await apiCall<ApiEquipo>(
              "/api/equipos",
              token(),
              {
                method: "POST",
                body: { nombre: trimmed, categoriaId, tarifaDia: Math.round(tarifaDia * 100) / 100 },
              },
              "No se pudo registrar el equipo.",
            );
            set({
              equipos: [toEquipo(creado), ...get().equipos],
              audit: pushAudit(get().audit, {
                kind: "equipo_alta",
                actor: session!.email,
                rol: session!.rol,
                detail: `${creado.codigo} · ${creado.nombre}`,
              }),
            });
            void get().refresh();
            return { ok: true, message: `Equipo ${creado.codigo} registrado en la base de datos.` };
          } catch (err) {
            handleAuthError(err);
            return { ok: false, error: errorText(err, "No se pudo registrar el equipo.") };
          }
        },
        addAlquiler: async ({ equipoId, clienteNombre, clienteDni, inicio, fin }) => {
          const session = get().session;
          if (!can(session?.rol, "alquileres")) {
            get().deny("Alquiler denegado: sesión insuficiente.");
            return { ok: false, error: "No tiene permiso para registrar alquileres." };
          }
          const nombre = sanitizeName(clienteNombre);
          const dni = clienteDni.replace(/\D/g, "").slice(0, 8);
          if (!nombre) return { ok: false, error: "El nombre del cliente es obligatorio." };
          if (dni.length !== 8) return { ok: false, error: "El DNI debe tener 8 dígitos." };
          if (!equipoId) return { ok: false, error: "Seleccione un equipo." };
          if (!inicio || !fin) return { ok: false, error: "Indique las fechas de inicio y fin." };
          if (fin <= inicio) {
            return { ok: false, error: "La fecha de fin debe ser posterior al inicio." };
          }
          try {
            const creado = await apiCall<ApiAlquiler>(
              "/api/alquileres",
              token(),
              {
                method: "POST",
                body: { equipoId: Number(equipoId), clienteNombre: nombre, clienteDni: dni, inicio, fin },
              },
              "No se pudo registrar el alquiler.",
            );
            set({
              audit: pushAudit(get().audit, {
                kind: "alquiler_alta",
                actor: session!.email,
                rol: session!.rol,
                detail: `${creado.codigo} · ${creado.equipoCodigo} · DNI ${dni.slice(0, 2)}****`,
              }),
            });
            await get().refresh();
            return {
              ok: true,
              message: `Alquiler ${creado.codigo} registrado. Total calculado por el servidor: S/ ${Number(creado.total).toFixed(2)}.`,
            };
          } catch (err) {
            handleAuthError(err);
            return { ok: false, error: errorText(err, "No se pudo registrar el alquiler.") };
          }
        },
        devolver: async ({ alquilerId, condicion, observaciones }) => {
          const session = get().session;
          if (!can(session?.rol, "devoluciones")) {
            get().deny("Devolución denegada: sesión insuficiente.");
            return { ok: false, error: "No tiene permiso para registrar devoluciones." };
          }
          if (!condicion) return { ok: false, error: "Seleccione el estado del equipo." };
          const notes = sanitizeText(observaciones, 250);
          if ((condicion === "danado" || condicion === "perdido") && !notes) {
            return {
              ok: false,
              error: "Las observaciones son obligatorias si el equipo está dañado o perdido.",
            };
          }
          try {
            const r = await apiCall<ApiAlquiler>(
              `/api/alquileres/${encodeURIComponent(alquilerId)}/devolucion`,
              token(),
              { method: "POST", body: { condicion: condicion.toUpperCase(), observaciones: notes } },
              "No se pudo registrar la devolución.",
            );
            set({
              audit: pushAudit(get().audit, {
                kind: "devolucion",
                actor: session!.email,
                rol: session!.rol,
                detail: `${r.codigo} · ${condicion}`,
              }),
            });
            await get().refresh();
            const mora = Number(r.mora ?? 0);
            return {
              ok: true,
              message:
                mora > 0
                  ? `Devolución de ${r.codigo} registrada. Mora por atraso: S/ ${mora.toFixed(2)}.`
                  : `Devolución de ${r.codigo} registrada.`,
            };
          } catch (err) {
            handleAuthError(err);
            return { ok: false, error: errorText(err, "No se pudo registrar la devolución.") };
          }
        },
        addIncidente: async (input) => {
          const session = get().session;
          if (!can(session?.rol, "incidentes")) {
            return { ok: false, error: "Inicie sesión para reportar un incidente." };
          }
          const titulo = sanitizeText(input.titulo, 120);
          const descripcion = sanitizeText(input.descripcion, 1000);
          if (titulo.length < 5) return { ok: false, error: "El título debe tener al menos 5 caracteres." };
          if (descripcion.length < 10) {
            return { ok: false, error: "Describa el problema con al menos 10 caracteres." };
          }
          try {
            const t = await apiCall<Ticket>(
              "/api/incidentes",
              token(),
              { method: "POST", body: { ...input, titulo, descripcion } },
              "No se pudo registrar el incidente.",
            );
            set({
              incidentes: [t, ...get().incidentes],
              audit: pushAudit(get().audit, {
                kind: "incidente_alta",
                actor: session!.email,
                rol: session!.rol,
                detail: `${t.codigo} · ${t.prioridad}`,
              }),
            });
            return {
              ok: true,
              message: `Ticket ${t.codigo} registrado con prioridad ${t.prioridad} (${t.prioridadNombre}). Soporte responde antes de ${t.venceRespuesta.slice(11, 16)}.`,
            };
          } catch (err) {
            handleAuthError(err);
            return { ok: false, error: errorText(err, "No se pudo registrar el incidente.") };
          }
        },
        updateIncidente: async (id, input) => {
          const session = get().session;
          try {
            const body: TicketUpdate = {};
            if (input.estado) body.estado = input.estado;
            if (input.asignadoAId) body.asignadoAId = input.asignadoAId;
            if (input.solucion) body.solucion = sanitizeText(input.solucion, 1000);
            if (input.comentario) body.comentario = sanitizeText(input.comentario, 500);
            const t = await apiCall<Ticket>(
              `/api/incidentes/${id}`,
              token(),
              { method: "PUT", body },
              "No se pudo actualizar el ticket.",
            );
            set({
              incidentes: get().incidentes.map((x) => (x.id === id ? t : x)),
              audit: pushAudit(get().audit, {
                kind: "incidente_gestion",
                actor: session?.email ?? "anónimo",
                rol: session?.rol,
                detail: `${t.codigo} → ${t.estadoNombre}`,
              }),
            });
            return { ok: true, message: `Ticket ${t.codigo} actualizado (${t.estadoNombre}).` };
          } catch (err) {
            handleAuthError(err);
            return { ok: false, error: errorText(err, "No se pudo actualizar el ticket.") };
          }
        },
        getIncidente: async (id) => {
          try {
            return await apiCall<Ticket>(`/api/incidentes/${id}`, token());
          } catch (err) {
            handleAuthError(err);
            return null;
          }
        },
      };
    },
    {
      name: "rentamax-v3",
      skipHydration: true,
      // Solo se guardan en el navegador la sesión (JWT), la bitácora local y los bloqueos de login.
      // Inventario, alquileres e incidentes viven en MySQL y se piden al API.
      partialize: (s) => ({
        session: s.session,
        audit: s.audit,
        lockouts: s.lockouts,
      }),
    },
  ),
);

export type AlertItem = {
  id: string;
  tone: "danger" | "warning" | "info";
  title: string;
  detail: string;
  href?: string;
};

export function selectKpis(equipos: Equipo[], alquileres: Alquiler[]) {
  const today = todayIso();
  return {
    total: equipos.filter((e) => e.estado !== "baja").length,
    disponibles: equipos.filter((e) => e.estado === "disponible").length,
    alquilados: equipos.filter((e) => e.estado === "alquilado").length,
    mantenimiento: equipos.filter((e) => e.estado === "mantenimiento").length,
    atrasados: alquileres.filter((a) => rentalStatus(a, today) === "atrasado").length,
  };
}

export function selectAlerts(equipos: Equipo[], alquileres: Alquiler[]): AlertItem[] {
  const today = todayIso();
  const alerts: AlertItem[] = [];

  for (const a of alquileres) {
    if (rentalStatus(a, today) !== "atrasado") continue;
    const equipo = equipos.find((e) => e.id === a.equipoId);
    const late = daysLate(a.fin, today);
    alerts.push({
      id: `late-${a.id}`,
      tone: "danger",
      title: `${a.codigo} atrasado ${late} ${late === 1 ? "día" : "días"}`,
      detail: `${equipo?.nombre ?? "Equipo"} · ${a.clienteNombre}`,
      href: `/devoluciones/${a.id}`,
    });
  }

  for (const e of equipos) {
    if (e.estado !== "mantenimiento" || !e.mantenimientoDesde) continue;
    const days = isoDayDiff(todayIso(), e.mantenimientoDesde);
    if (days >= 7) {
      alerts.push({
        id: `mnt-${e.id}`,
        tone: "warning",
        title: `${e.codigo} en mantenimiento ${days} días`,
        detail: e.nombre,
        href: "/inventario",
      });
    }
  }

  for (const a of alquileres) {
    if (a.estado !== "activo") continue;
    const remaining = isoDayDiff(a.fin, today);
    if (remaining === 0) {
      const equipo = equipos.find((e) => e.id === a.equipoId);
      alerts.push({
        id: `due-today-${a.id}`,
        tone: "warning",
        title: `${equipo?.codigo ?? a.codigo} vence hoy`,
        detail: `${equipo?.nombre ?? "Equipo"} · ${a.clienteNombre}`,
        href: `/devoluciones/${a.id}`,
      });
    } else if (remaining === 1) {
      const equipo = equipos.find((e) => e.id === a.equipoId);
      alerts.push({
        id: `due-tom-${a.id}`,
        tone: "info",
        title: `${equipo?.codigo ?? a.codigo} vence mañana`,
        detail: `${equipo?.nombre ?? "Equipo"} · ${a.clienteNombre}`,
        href: `/devoluciones/${a.id}`,
      });
    }
  }

  return alerts;
}


