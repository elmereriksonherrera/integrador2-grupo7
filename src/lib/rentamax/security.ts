export type Rol = "Operador" | "Supervisora" | "Administrador";

export const SESSION_IDLE_MS = 30 * 60 * 1000;
export const SESSION_MAX_MS = 8 * 60 * 60 * 1000;
export const LOGIN_MAX_FAILS = 5;
export const LOGIN_LOCK_MS = 2 * 60 * 1000;
export const AUDIT_LIMIT = 80;

export const PERMISSIONS = {
  dashboard: ["Operador", "Supervisora", "Administrador"],
  inventario_ver: ["Operador", "Supervisora", "Administrador"],
  inventario_alta: ["Supervisora", "Administrador"],
  alquileres: ["Operador", "Supervisora", "Administrador"],
  devoluciones: ["Operador", "Supervisora", "Administrador"],
  dni_completo: ["Supervisora", "Administrador"],
  kpis_completos: ["Supervisora", "Administrador"],
  seguridad: ["Administrador"],
  sincronizar: ["Operador", "Supervisora", "Administrador"],
  incidentes: ["Operador", "Supervisora", "Administrador"],
  incidentes_gestion: ["Supervisora", "Administrador"],
  ayuda: ["Operador", "Supervisora", "Administrador"],
} as const;

export type Permission = keyof typeof PERMISSIONS;

export function can(rol: Rol | null | undefined, permission: Permission) {
  if (!rol) return false;
  return (PERMISSIONS[permission] as readonly Rol[]).includes(rol);
}

export function roleLabel(rol: Rol) {
  if (rol === "Operador") return "Operador de piso";
  if (rol === "Supervisora") return "Supervisión de local";
  return "Administración";
}

export function roleSummary(rol: Rol) {
  if (rol === "Operador") {
    return "Registra alquileres y devoluciones. Consulta inventario. No da de alta equipos ni ve el DNI completo.";
  }
  if (rol === "Supervisora") {
    return "Opera el local, da de alta equipos, ve indicadores y DNI completo, y atiende incidentes (soporte N2). No ve la bitácora de seguridad.";
  }
  return "Acceso total: inventario, operación, gestión de incidentes (soporte N3) y bitácora de seguridad.";
}

/**
 * Una sola pasada que elimina los caracteres peligrosos (< > " ' ` \\). Corrige la alerta #1 de CodeQL
 * ("Incomplete multi-character sanitization"): ya no se intenta quitar etiquetas completas con una
 * expresion que podia dejar fragmentos. React escapa la salida y el backend vuelve a validar (@Pattern).
 */
export function sanitizeText(input: string, max = 120) {
  return input
    .replace(/[<>"'`\\]/g, "")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, max);
}

export function sanitizeName(input: string) {
  return sanitizeText(input, 80).replace(/[^\p{L}\p{N}\s.\-/]/gu, "");
}

export function maskDni(dni: string) {
  // Si el servidor ya lo envio enmascarado (rol sin VER_DOC_COMPLETO), se muestra tal cual.
  if (dni.includes("*")) return dni;
  const d = dni.replace(/\D/g, "");
  if (d.length !== 8) return "********";
  return `${d.slice(0, 2)}****${d.slice(6)}`;
}

export function formatDniForRole(dni: string, rol?: Rol | null) {
  return can(rol, "dni_completo") ? dni : maskDni(dni);
}

export function sessionExpired(
  issuedAt: number,
  lastSeen: number,
  now = Date.now(),
  tokenExpiresAt?: number,
) {
  // El JWT del servidor trae su propia expiracion: cuando vence, el API responde 401.
  if (tokenExpiresAt && now >= tokenExpiresAt) return "vencimiento del token";
  if (now - lastSeen > SESSION_IDLE_MS) return "inactividad";
  if (now - issuedAt > SESSION_MAX_MS) return "tiempo máximo";
  return null;
}

export function remainingLockMs(until: number, now = Date.now()) {
  return Math.max(0, until - now);
}

export function formatLock(ms: number) {
  const s = Math.ceil(ms / 1000);
  const m = Math.floor(s / 60);
  const r = s % 60;
  if (m <= 0) return `${r}s`;
  return `${m}:${String(r).padStart(2, "0")}`;
}
