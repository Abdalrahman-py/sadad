export const PERMISSIONS = {
  contacts: "جهات الاتصال",
  debts: "الديون",
  payments: "الدفعات",
  reports: "الكشوفات والتقارير",
  analytics: "الإحصائيات",
  export: "التصدير",
  whatsapp: "WhatsApp",
  appLock: "قفل التطبيق",
} as const;

export type Permission = keyof typeof PERMISSIONS;

/** Every permission, true when its box is ticked. */
export function readPermissions(form: FormData): Record<Permission, boolean> {
  const ticked = new Set(form.getAll("perm"));
  return Object.fromEntries(
    Object.keys(PERMISSIONS).map((name) => [name, ticked.has(name)]),
  ) as Record<Permission, boolean>;
}
