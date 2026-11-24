/**
 * Plugin JSDoc: pokazuje funkcje z wnętrza komponentów na stronie ich modułu.
 */
exports.handlers = {
    /**
     * Przenosi funkcję wewnętrzną komponentu do modułu.
     *
     * @param {object} e zdarzenie z nowym opisem symbolu
     */
    newDoclet(e) {
        const doclet = e.doclet;
        const match = /^(module:[^~]+)~([^~]+)$/.exec(doclet.memberof || '');
        if (!match || doclet.scope !== 'inner' || doclet.undocumented) return;
        // Dopisuje nazwę komponentu do opisu
        doclet.memberof = match[1];
        doclet.longname = `${match[1]}~${match[2]}.${doclet.name}`;
        doclet.name = `${match[2]}.${doclet.name}`;
    }
};
