import type { components } from './acceso';
import type { components as concurso } from './concurso';

type Esquemas = components['schemas'];
export type Asignatura = Esquemas['Asignatura'];
export type Carrera = Esquemas['Carrera'];
export type ConfiguracionAcceso = Esquemas['ConfiguracionAcceso'];
export type Cuenta = Esquemas['Cuenta'];
export type CuentaCreada = Esquemas['CuentaCreada'];
export type ClaveTemporal = Esquemas['ClaveTemporal'];
export type Docente = Esquemas['Docente'];
export type EdicionAsignatura = Esquemas['EdicionAsignatura'];
export type EdicionCarrera = Esquemas['EdicionCarrera'];
export type EdicionCuenta = Esquemas['EdicionCuenta'];
export type EdicionPeriodo = Esquemas['EdicionPeriodo'];
export type EdicionUnidad = Esquemas['EdicionUnidad'];
export type EntradaHistorial = Esquemas['EntradaHistorial'];
export type NuevoRol = Esquemas['NuevoRol'];
export type PaginaCuenta = Esquemas['PaginaCuenta'];
export type Periodo = Esquemas['Periodo'];
export type RegistroEstudiante = Esquemas['RegistroEstudiante'];
export type Responsable = Esquemas['Responsable'];
export type RolAsignado = Esquemas['RolAsignado'];
export type SesionIniciada = Esquemas['SesionIniciada'];
export type Unidad = Esquemas['Unidad'];

type Concurso = concurso['schemas'];
/** El generador pierde el «puede ser nulo» de los campos que son otro tipo. */
type ConNulos<T, C extends keyof T> = Omit<T, C> & { [K in C]: T[K] | null };
export type AsignaturaDisponible = Concurso['AsignaturaDisponible'];
export type CierrePropuesto = Concurso['CierrePropuesto'];
export type Convocatoria = ConNulos<Concurso['Convocatoria'], 'bases'>;
export type EdicionConvocatoria = ConNulos<Concurso['EdicionConvocatoria'], 'tipo'>;
export type EtapaConvocatoria = Concurso['EtapaConvocatoria'];
export type OpcionesConvocatoria = ConNulos<Concurso['OpcionesConvocatoria'], 'version'>;
export type ResumenConvocatoria = Concurso['ResumenConvocatoria'];
