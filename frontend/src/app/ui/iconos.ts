import {
  CalendarRange, Check, ChevronDown, Circle, CircleCheck, CircleUser, CircleX, Info, KeyRound, Landmark, LogOut, Menu, PanelLeft, Plus, UserCheck, UserMinus,
  UserRoundCog, X, type LucideIconData,
} from 'lucide-angular';

/** Iconos disponibles, por nombre. */
export const ICONOS: Record<string, LucideIconData> = {
  'calendar-range': CalendarRange, check: Check, 'chevron-down': ChevronDown, circle: Circle, 'circle-check': CircleCheck, 'circle-user': CircleUser,
  'circle-x': CircleX, info: Info, 'key-round': KeyRound, landmark: Landmark, 'log-out': LogOut, menu: Menu, 'panel-left': PanelLeft, plus: Plus,
  'user-check': UserCheck, 'user-cog': UserRoundCog, 'user-minus': UserMinus, x: X,
};
