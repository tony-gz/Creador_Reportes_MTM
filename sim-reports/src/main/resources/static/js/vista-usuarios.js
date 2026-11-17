// Pantalla "Usuarios" del superadmin (spec 12, punto 3; D-024).

import { api } from './api.js';
import { caja, cajaError, el, poner, tabla } from './dom.js';
import { fechaHora, rol } from './formato.js';

export async function mostrarUsuarios(contenedor, sesion) {
  const mensajes = el('div', { 'aria-live': 'polite' });
  const lista = el('div', {}, el('p', { class: 'cargando' }, 'Cargando…'));

  /** Muestra una contraseña temporal recién asignada, con botón para copiarla. */
  function avisarTemporal(titulo, u) {
    const estado = el('span', { class: 'suave', 'aria-live': 'polite' });
    const copiar = el('button', { type: 'button', class: 'boton boton-secundario boton-chico' }, 'Copiar');
    copiar.addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText(u.passwordTemporal);
        estado.textContent = 'Copiada.';
      } catch {
        estado.textContent = 'Selecciónala y cópiala a mano.';
      }
    });
    poner(mensajes, caja('ok', titulo,
      el('p', {}, `Contraseña temporal de ${u.usuario}:`),
      el('div', { class: 'acciones' }, el('span', { class: 'password-temporal' }, u.passwordTemporal), copiar, estado),
      el('p', { class: 'ayuda' }, 'Solo se muestra esta vez. Compártela por un medio seguro; al entrar le pedirá cambiarla.')));
  }

  async function accion(boton, hacer, alTerminar) {
    boton.disabled = true;
    try {
      const r = await hacer();
      alTerminar?.(r);
      await recargar();
    } catch (e) {
      poner(mensajes, cajaError(e, 'No se pudo completar'));
      boton.disabled = false;
    }
  }

  function acciones(u) {
    if (u.usuario === sesion.usuario) return el('span', { class: 'suave' }, 'Tú');
    const botones = [];
    const b = (texto, hacer, alTerminar, confirmar) => {
      const boton = el('button', { type: 'button', class: 'boton boton-secundario boton-chico' }, texto);
      boton.addEventListener('click', () => {
        if (confirmar && !window.confirm(confirmar)) return;
        accion(boton, hacer, alTerminar);
      });
      botones.push(boton);
    };
    b(u.activo ? 'Desactivar' : 'Activar', () => api.cambiarActivo(u.id, !u.activo),
      (r) => poner(mensajes, caja('ok', null, `${r.usuario} quedó ${r.activo ? 'activo' : 'desactivado'}.`)),
      u.activo ? `¿Desactivar a ${u.usuario}? Se cerrará su sesión y no podrá entrar.` : null);
    const otroRol = u.rol === 'SUPERADMIN' ? 'USUARIO' : 'SUPERADMIN';
    b(`Hacer ${rol(otroRol).toLowerCase()}`, () => api.cambiarRol(u.id, otroRol),
      (r) => poner(mensajes, caja('ok', null, `${r.usuario} ahora es ${rol(r.rol).toLowerCase()}.`)),
      `¿Cambiar a ${u.usuario} a ${rol(otroRol).toLowerCase()}? Tendrá que volver a entrar.`);
    b('Restablecer contraseña', () => api.restablecer(u.id),
      (r) => avisarTemporal('Contraseña restablecida', r),
      `¿Restablecer la contraseña de ${u.usuario}? Se cerrará su sesión y tendrá que entrar con una temporal.`);
    if (u.bloqueadoHasta) {
      b('Desbloquear', () => api.desbloquear(u.id),
        (r) => poner(mensajes, caja('ok', null, `${r.usuario} ya puede entrar.`)));
    }
    return el('div', { class: 'acciones-fila' }, botones);
  }

  function estado(u) {
    if (!u.activo) return el('span', { class: 'etiqueta-estado estado-error' }, 'Desactivado');
    if (u.bloqueadoHasta) return el('span', { class: 'etiqueta-estado estado-alerta' }, `Bloqueado hasta ${fechaHora(u.bloqueadoHasta)}`);
    if (u.debeCambiarPassword) return el('span', { class: 'etiqueta-estado estado-alerta' }, 'Contraseña temporal');
    return el('span', { class: 'etiqueta-estado estado-ok' }, 'Activo');
  }

  async function recargar() {
    try {
      const usuarios = await api.usuarios();
      poner(lista, tabla(
        [{ titulo: 'Usuario', mono: true }, { titulo: 'Nombre' }, { titulo: 'Rol' }, { titulo: 'Estado' }, { titulo: 'Último acceso' }, { titulo: 'Acciones' }],
        usuarios.map((u) => [u.usuario, u.nombreCompleto, rol(u.rol), estado(u),
          u.ultimoAcceso ? fechaHora(u.ultimoAcceso) : el('span', { class: 'suave' }, 'Nunca'), acciones(u)])));
    } catch (e) {
      poner(lista, cajaError(e));
    }
  }

  const boton = el('button', { type: 'submit', class: 'boton' }, 'Crear usuario');
  const formulario = el('form', { class: 'formulario', novalidate: true },
    el('div', { class: 'fila-campos' },
      el('div', { class: 'campo' },
        el('label', { for: 'nuevo-usuario' }, 'Usuario'),
        el('input', { type: 'text', id: 'nuevo-usuario', autocomplete: 'off', autocapitalize: 'none', spellcheck: 'false', required: true }),
        el('span', { class: 'ayuda' }, '3 a 50: letras sin acentos, números, punto, guion.')),
      el('div', { class: 'campo' },
        el('label', { for: 'nuevo-nombre' }, 'Nombre completo'),
        el('input', { type: 'text', id: 'nuevo-nombre', autocomplete: 'off', required: true })),
      el('div', { class: 'campo' },
        el('label', { for: 'nuevo-rol' }, 'Rol'),
        el('select', { id: 'nuevo-rol' },
          el('option', { value: 'USUARIO', selected: true }, 'Usuario: genera reportes'),
          el('option', { value: 'SUPERADMIN' }, 'Superadmin: además administra usuarios')))),
    el('div', { class: 'acciones' }, boton));

  formulario.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    boton.disabled = true;
    try {
      const u = await api.crearUsuario(formulario.querySelector('#nuevo-usuario').value,
        formulario.querySelector('#nuevo-nombre').value, formulario.querySelector('#nuevo-rol').value);
      formulario.reset();
      avisarTemporal(`Usuario ${u.usuario} creado`, u);
      await recargar();
    } catch (e) {
      poner(mensajes, cajaError(e, 'No se creó el usuario'));
    } finally {
      boton.disabled = false;
    }
  });

  poner(contenedor,
    el('h2', {}, 'Usuarios'),
    el('p', { class: 'subtitulo' }, 'Quién puede entrar a la app. Los usuarios no se borran: se desactivan, para conservar su actividad.'),
    el('section', { class: 'tarjeta' }, el('h3', {}, 'Nuevo usuario'), formulario),
    mensajes,
    el('section', { class: 'tarjeta' }, el('h3', {}, 'Todos los usuarios'), lista));
  await recargar();
}
