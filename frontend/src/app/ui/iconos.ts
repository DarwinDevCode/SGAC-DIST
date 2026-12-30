import {
  BadgeCheck, Ban, Bell, BookOpen, Calendar, CalendarOff, CalendarRange, Check, ChevronDown, ChevronLeft, ChevronRight, Circle, CircleCheck, CircleUser, CircleX, ClipboardCheck, ClipboardList, Clock, Download, FileText, GraduationCap, History, Info, KeyRound, Landmark, ListChecks, Lock, LogOut,
  Megaphone, Menu, MessageSquareWarning, PanelLeft, Pencil, Plus, Send, Trash2, TriangleAlert, Undo2, Upload, UserCheck, UserMinus, UserRoundCog, X, type LucideIconData,
} from 'lucide-angular';

/** Iconos disponibles, por nombre. */
export const ICONOS: Record<string, LucideIconData> = {
  'badge-check': BadgeCheck, bell: Bell, 'book-open': BookOpen, 'calendar-off': CalendarOff, history: History, 'chevron-left': ChevronLeft, 'chevron-right': ChevronRight, ban: Ban, 'clipboard-check': ClipboardCheck, 'clipboard-list': ClipboardList, clock: Clock, 'message-square-warning': MessageSquareWarning, undo: Undo2,
   calendar: Calendar, 'calendar-range': CalendarRange, check: Check, 'chevron-down': ChevronDown, circle: Circle,
  'circle-check': CircleCheck, 'circle-user': CircleUser, 'circle-x': CircleX, download: Download, 'file-text': FileText, 'graduation-cap': GraduationCap, info: Info, 'key-round': KeyRound,
  landmark: Landmark, 'list-checks': ListChecks, lock: Lock, 'log-out': LogOut, megaphone: Megaphone, menu: Menu, 'panel-left': PanelLeft, pencil: Pencil, plus: Plus, send: Send, 'trash-2': Trash2, 'triangle-alert': TriangleAlert,
  upload: Upload, 'user-check': UserCheck, 'user-cog': UserRoundCog, 'user-minus': UserMinus, x: X,
};
