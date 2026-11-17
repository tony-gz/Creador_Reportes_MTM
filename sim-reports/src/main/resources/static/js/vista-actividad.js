// Pantalla "Actividad" del superadmin (spec 12, punto 4; D-025).

import { api } from './api.js';
import { cajaError, el, poner, tabla } from './dom.js';
import { cantidad, fechaHora, tipoActividad } from './formato.js';

export async function mostrarActividad(contenedor) {
  const resultado = el('div', {}, el('p', { class: 'cargando' }, 'Cargando…'));
  const filtroUsuario = el('select', { id: 'filtro-usuario', class: 'chico' }, el('option', { value: '' }, 'Todos'));
  const filtroTipo = el('select', { id: 'filtro-tipo', class: 'chico' }, el('option', { value: '' }, 'Todas'));
  let pagina = 0;

  async function cargar() {
    try {
      const datos = await api.actividad({ usuarioId: filtroUsuario.value, tipo: filtroTipo.value, pagina });
      const anterior = el('button', { type: 'button', class: 'boton boton-secundario boton-chico', disabled: datos.pagina === 0 }, 'Más recientes');
      const siguiente = el('button', { type: 'button', class: 'boton boton-secundario boton-chico', disabled: datos.pagina + 1 >= datos.totalPaginas }, 'Más antiguas');
      anterior.addEventListener('click', () => { pagina -= 1; cargar(); });
      siguiente.addEventListener('click', () => { pagina += 1; cargar(); });
      poner(resultado,
        datos.elementos.length === 0 ? el('p', { class: 'vacio' }, 'Sin actividad.') : tabla(
          [{ titulo: 'Fecha' }, { titulo: 'Usuario', mono: true }, { titulo: 'Acción' }, { titulo: 'Detalle' }, { titulo: 'IP', mono: true }],
          datos.elementos.map((a) => [fechaHora(a.fecha), a.nombreUsuario, tipoActividad(a.tipo), a.detalle, a.ip ?? ''])),
        el('div', { class: 'paginacion' },
          el('span', { class: 'suave' }, `${cantidad(datos.total)} registros · página ${datos.totalPaginas === 0 ? 0 : datos.pagina + 1} de ${datos.totalPaginas}`),
          anterior, siguiente));
    } catch (e) {
      poner(resultado, cajaError(e));
    }
  }

  for (const filtro of [filtroUsuario, filtroTipo]) {
    filtro.addEventListener('change', () => { pagina = 0; cargar(); });
  }
  const recargar = el('button', { type: 'button', class: 'boton boton-secundario' }, 'Actualizar');
  recargar.addEventListener('click', cargar);

  poner(contenedor,
    el('h2', {}, 'Actividad'),
    el('p', { class: 'subtitulo' }, 'Quién usó la app, cuándo y desde dónde. No incluye nada del contenido de los archivos.'),
    el('section', { class: 'tarjeta' },
      el('div', { class: 'fila-campos' },
        el('div', { class: 'campo' }, el('label', { for: 'filtro-usuario' }, 'Usuario'), filtroUsuario),
        el('div', { class: 'campo' }, el('label', { for: 'filtro-tipo' }, 'Acción'), filtroTipo),
        el('div', { class: 'campo acciones' }, recargar)),
      el('div', { class: 'espaciado' }),
      resultado));

  try {
    const [usuarios, tipos] = await Promise.all([api.usuarios(), api.tiposActividad()]);
    filtroUsuario.append(...usuarios.map((u) => el('option', { value: u.id }, `${u.usuario} (${u.nombreCompleto})`)));
    filtroTipo.append(...tipos.map((t) => el('option', { value: t }, tipoActividad(t))));
  } catch (e) {
    poner(resultado, cajaError(e));
    return;
  }
  await cargar();
}
