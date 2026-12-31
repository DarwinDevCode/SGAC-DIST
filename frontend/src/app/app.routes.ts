import { Routes } from '@angular/router';
import { Marco } from './marco/marco';
import { MarcoPublico } from './marco/marco-publico';
import { guardaCambioClave, guardaRol, guardaSesion, guardaSinSesion, redirigirInicio } from './sesion/guardas';

export const routes: Routes = [
  // Va primero: el marco público también empieza en la dirección vacía y la dejaría sin contenido
  { path: '', pathMatch: 'full', canActivate: [guardaSesion, redirigirInicio], children: [] },
  {
    path: '',
    component: MarcoPublico,
    children: [
      { path: 'ingresar', title: 'Iniciar sesión · SGAC', canActivate: [guardaSinSesion], loadComponent: () => import('./paginas/acceso/ingresar').then((m) => m.Ingresar) },
      { path: 'crear-cuenta', title: 'Crear cuenta · SGAC', canActivate: [guardaSinSesion], loadComponent: () => import('./paginas/acceso/crear-cuenta').then((m) => m.CrearCuenta) },
      { path: 'restablecer', title: 'Restablecer la contraseña · SGAC', canActivate: [guardaSinSesion], loadComponent: () => import('./paginas/acceso/restablecer').then((m) => m.Restablecer) },
      { path: 'cambiar-clave', title: 'Cambiar la contraseña · SGAC', canActivate: [guardaCambioClave], loadComponent: () => import('./paginas/acceso/cambiar-clave').then((m) => m.CambiarClave) },
    ],
  },
  {
    path: '',
    component: Marco,
    canActivate: [guardaSesion],
    children: [
      { path: 'inicio', title: 'Mi cuenta · SGAC', loadComponent: () => import('./paginas/comun/mi-cuenta').then((m) => m.MiCuenta) },
      { path: 'avisos', title: 'Avisos · SGAC', loadComponent: () => import('./paginas/comun/avisos').then((m) => m.PaginaAvisos) },
      { path: 'no-permitido', title: 'Acceso no permitido · SGAC', loadComponent: () => import('./paginas/comun/no-permitido').then((m) => m.NoPermitido) },
      {
        path: 'administrador',
        canActivateChild: [guardaRol('ADMINISTRADOR')],
        children: [
          { path: 'usuarios', title: 'Usuarios y roles · SGAC', loadComponent: () => import('./paginas/administrador/usuarios').then((m) => m.Usuarios) },
          { path: 'usuarios/nueva', title: 'Nueva cuenta · SGAC', loadComponent: () => import('./paginas/administrador/cuenta').then((m) => m.PaginaCuenta) },
          { path: 'usuarios/:id', title: 'Cuenta · SGAC', loadComponent: () => import('./paginas/administrador/cuenta').then((m) => m.PaginaCuenta) },
          { path: 'periodos', title: 'Períodos académicos · SGAC', loadComponent: () => import('./paginas/administrador/periodos').then((m) => m.Periodos) },
          { path: 'estructura', title: 'Estructura académica · SGAC', loadComponent: () => import('./paginas/administrador/estructura').then((m) => m.Estructura) },
          { path: 'docentes', title: 'Docentes responsables · SGAC', loadComponent: () => import('./paginas/administrador/docentes').then((m) => m.Docentes) },
          { path: '', pathMatch: 'full', redirectTo: 'usuarios' },
        ],
      },
      {
        path: 'gestor',
        canActivateChild: [guardaRol('GESTOR_NORMATIVO')],
        children: [
          { path: 'reglamentos', title: 'Reglamentos · SGAC', loadComponent: () => import('./paginas/gestor/reglamentos').then((m) => m.Reglamentos) },
          { path: 'reglamentos/:id', title: 'Reglamento · SGAC', loadComponent: () => import('./paginas/gestor/reglamento').then((m) => m.PaginaReglamento) },
          { path: 'dias-no-laborables', title: 'Días no laborables · SGAC', loadComponent: () => import('./paginas/gestor/dias').then((m) => m.DiasNoLaborables) },
          { path: '', pathMatch: 'full', redirectTo: 'reglamentos' },
        ],
      },
      {
        path: 'coordinador',
        canActivateChild: [guardaRol('COORDINADOR')],
        children: [
          { path: 'convocatorias', title: 'Convocatorias · SGAC', loadComponent: () => import('./paginas/coordinador/convocatorias').then((m) => m.Convocatorias) },
          { path: 'convocatorias/nueva', title: 'Nueva convocatoria · SGAC', loadComponent: () => import('./paginas/coordinador/convocatoria-editor').then((m) => m.ConvocatoriaEditor) },
          { path: 'convocatorias/:id/editar', title: 'Editar convocatoria · SGAC', loadComponent: () => import('./paginas/coordinador/convocatoria-editor').then((m) => m.ConvocatoriaEditor) },
          { path: 'convocatorias/:id', title: 'Convocatoria · SGAC', loadComponent: () => import('./paginas/comun/convocatoria').then((m) => m.PaginaConvocatoria) },
          { path: 'convocatorias/:id/comision', title: 'Comisión de selección · SGAC', loadComponent: () => import('./paginas/coordinador/comision').then((m) => m.PaginaComision) },
          { path: 'postulaciones', title: 'Postulaciones · SGAC', loadComponent: () => import('./paginas/revision/lista').then((m) => m.PorRevisar) },
          { path: 'postulaciones/:id', title: 'Postulación · SGAC', loadComponent: () => import('./paginas/revision/postulacion').then((m) => m.RevisionPostulacion) },
          { path: 'ayudantias', title: 'Ayudantías · SGAC', loadComponent: () => import('./paginas/coordinador/ayudantias').then((m) => m.PaginaAyudantias) },
          { path: 'ayudantias/designar/:id', title: 'Designar ayudante · SGAC', loadComponent: () => import('./paginas/coordinador/designar').then((m) => m.Designar) },
          { path: 'ayudantias/:id', title: 'Ayudantía · SGAC', loadComponent: () => import('./paginas/comun/ayudantia').then((m) => m.PaginaAyudantia) },
          { path: 'ayudantias/:id/reemplazo', title: 'Orden de reemplazo · SGAC', loadComponent: () => import('./paginas/cierre/reemplazo').then((m) => m.Reemplazo) },
          { path: 'ayudantias/:idReemplazada/reemplazo/:id', title: 'Designar reemplazo · SGAC', loadComponent: () => import('./paginas/coordinador/designar').then((m) => m.Designar) },
          { path: 'historial', title: 'Historial · SGAC', loadComponent: () => import('./paginas/historial/estudiantes').then((m) => m.EstudiantesConHistorial) },
          { path: 'historial/:id', title: 'Historial del estudiante · SGAC', loadComponent: () => import('./paginas/historial/historial').then((m) => m.HistorialDeEstudiante) },
          { path: '', pathMatch: 'full', redirectTo: 'convocatorias' },
        ],
      },
      {
        path: 'docente',
        canActivateChild: [guardaRol('DOCENTE')],
        children: [
          { path: 'postulaciones', title: 'Postulaciones · SGAC', loadComponent: () => import('./paginas/revision/lista').then((m) => m.PorRevisar) },
          { path: 'postulaciones/:id', title: 'Postulación · SGAC', loadComponent: () => import('./paginas/revision/postulacion').then((m) => m.RevisionPostulacion) },
          { path: 'ayudantias', title: 'Mis ayudantes · SGAC', loadComponent: () => import('./paginas/seguimiento/ayudantes').then((m) => m.Ayudantes) },
          { path: 'ayudantias/:id', title: 'Ayudantía · SGAC', loadComponent: () => import('./paginas/comun/ayudantia').then((m) => m.PaginaAyudantia) },
          { path: 'actividades', title: 'Actividades por validar · SGAC', loadComponent: () => import('./paginas/seguimiento/por-validar').then((m) => m.PorValidar) },
          { path: 'ayudantias/:idAyudantia/actividades/:id', title: 'Actividad · SGAC', loadComponent: () => import('./paginas/seguimiento/actividad').then((m) => m.PaginaActividad) },
          { path: 'informes', title: 'Informes · SGAC', loadComponent: () => import('./paginas/seguimiento/informes').then((m) => m.InformesDeAyudantes) },
          { path: 'ayudantias/:idAyudantia/informes/:id', title: 'Informe de labores · SGAC', loadComponent: () => import('./paginas/seguimiento/informe').then((m) => m.PaginaInforme) },
          { path: '', pathMatch: 'full', redirectTo: 'postulaciones' },
        ],
      },
      {
        path: 'decano',
        canActivateChild: [guardaRol('DECANO')],
        children: [
          { path: 'convocatorias', title: 'Convocatorias · SGAC', loadComponent: () => import('./paginas/coordinador/convocatorias').then((m) => m.Convocatorias) },
          { path: 'convocatorias/:id', title: 'Convocatoria · SGAC', loadComponent: () => import('./paginas/comun/convocatoria').then((m) => m.PaginaConvocatoria) },
          { path: 'historial', title: 'Historial · SGAC', loadComponent: () => import('./paginas/historial/estudiantes').then((m) => m.EstudiantesConHistorial) },
          { path: 'historial/:id', title: 'Historial del estudiante · SGAC', loadComponent: () => import('./paginas/historial/historial').then((m) => m.HistorialDeEstudiante) },
          { path: 'ayudantias', title: 'Ayudantías · SGAC', loadComponent: () => import('./paginas/coordinador/ayudantias').then((m) => m.PaginaAyudantias) },
          { path: 'ayudantias/:id', title: 'Ayudantía · SGAC', loadComponent: () => import('./paginas/comun/ayudantia').then((m) => m.PaginaAyudantia) },
          { path: 'certificados', title: 'Certificados · SGAC', loadComponent: () => import('./paginas/cierre/certificados').then((m) => m.Certificados) },
          { path: '', pathMatch: 'full', redirectTo: 'ayudantias' },
        ],
      },
      {
        path: 'seleccion',
        canActivateChild: [guardaRol('DECANO', 'COORDINADOR', 'DOCENTE')],
        children: [
          { path: '', pathMatch: 'full', title: 'Selección · SGAC', loadComponent: () => import('./paginas/seleccion/concursos').then((m) => m.Concursos) },
          { path: 'asignaturas/:id', title: 'Concurso · SGAC', loadComponent: () => import('./paginas/seleccion/concurso').then((m) => m.PaginaConcurso) },
          { path: 'asignaturas/:id/citacion', title: 'Citación · SGAC', loadComponent: () => import('./paginas/seleccion/citaciones').then((m) => m.PaginaCitaciones) },
          { path: 'postulaciones/:id', title: 'Calificación · SGAC', loadComponent: () => import('./paginas/seleccion/evaluacion').then((m) => m.PaginaEvaluacion) },
        ],
      },
      {
        path: 'estudiante',
        canActivateChild: [guardaRol('ESTUDIANTE')],
        children: [
          { path: 'convocatorias', title: 'Convocatorias · SGAC', loadComponent: () => import('./paginas/estudiante/convocatorias').then((m) => m.ConvocatoriasPublicadas) },
          { path: 'convocatorias/:id', title: 'Convocatoria · SGAC', loadComponent: () => import('./paginas/comun/convocatoria').then((m) => m.PaginaConvocatoria) },
          { path: 'convocatorias/:id/postular/:idOferta', title: 'Postular · SGAC', loadComponent: () => import('./paginas/estudiante/postular').then((m) => m.Postular) },
          { path: 'ayudantias', title: 'Mis ayudantías · SGAC', loadComponent: () => import('./paginas/estudiante/ayudantias').then((m) => m.MisAyudantias) },
          { path: 'ayudantias/:id', title: 'Mi ayudantía · SGAC', loadComponent: () => import('./paginas/comun/ayudantia').then((m) => m.PaginaAyudantia) },
          { path: 'ayudantias/:idAyudantia/actividades/nueva', title: 'Registrar actividad · SGAC', loadComponent: () => import('./paginas/seguimiento/actividad').then((m) => m.PaginaActividad) },
          { path: 'ayudantias/:idAyudantia/actividades/:id', title: 'Actividad · SGAC', loadComponent: () => import('./paginas/seguimiento/actividad').then((m) => m.PaginaActividad) },
          { path: 'ayudantias/:idAyudantia/informes/nuevo', title: 'Informe de labores · SGAC', loadComponent: () => import('./paginas/seguimiento/informe').then((m) => m.PaginaInforme) },
          { path: 'ayudantias/:idAyudantia/informes/:id', title: 'Informe de labores · SGAC', loadComponent: () => import('./paginas/seguimiento/informe').then((m) => m.PaginaInforme) },
          { path: 'postulaciones', title: 'Mis postulaciones · SGAC', loadComponent: () => import('./paginas/estudiante/postulaciones').then((m) => m.Postulaciones) },
          { path: 'postulaciones/:id', title: 'Mi postulación · SGAC', loadComponent: () => import('./paginas/estudiante/postulacion').then((m) => m.PaginaPostulacion) },
          { path: '', pathMatch: 'full', redirectTo: 'convocatorias' },
        ],
      },
      { path: '**', title: 'Página no encontrada · SGAC', loadComponent: () => import('./paginas/comun/no-encontrada').then((m) => m.NoEncontrada) },
    ],
  },
];
