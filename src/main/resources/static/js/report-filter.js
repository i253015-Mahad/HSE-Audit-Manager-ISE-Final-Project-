/* ============================================================
   Live filtering for the report list (GET /reports?status=&projectId=
   &incidentType=&severity=).

   The form stays a plain GET form: without JavaScript the selects still
   submit on Enter and the server renders the same filtered view. With
   JavaScript, every change is applied immediately — no Apply button — by
   fetching the SAME route with &partial=true and swapping only the
   #report-results fragment, so the URL, the report count and the rows all
   stay in step without a full page reload.

   Access control is untouched: ReportViewingUseCase.list() runs for the
   partial response too, and a filter can only ever NARROW the actor's own
   role-scoped visibility (AGENTS.md §8). This file is only loaded by
   report/list.html.
   ============================================================ */
(function () {
    'use strict';

    var form = document.getElementById('filter-form');
    var results = document.getElementById('report-results');
    var selects = form ? form.querySelectorAll('select') : [];
    if (!form || !results || !selects.length) {
        return;
    }

    var inFlight = null;

    /** Current filters as query params (without the partial flag). */
    function filterParams() {
        var params = new URLSearchParams();
        // status uses ALL as its "no filter" sentinel (ReportFilter.hasStatus).
        var status = document.getElementById('status');
        if (status && status.value && status.value !== 'ALL') {
            params.set('status', status.value);
        }
        ['projectId', 'incidentType', 'severity'].forEach(function (name) {
            var field = document.getElementById(name);
            if (field && field.value) {
                params.set(name, field.value);
            }
        });
        return params;
    }

    /** Put the active filters in the address bar so the view stays shareable. */
    function syncUrl() {
        var qs = filterParams().toString();
        history.replaceState(null, '', qs ? '/reports?' + qs : '/reports');
    }

    function clearBusy(element) {
        element.removeAttribute('aria-busy');
        element.classList.remove('is-updating');
    }

    /** Apply the current filters live. Any pending request is aborted first. */
    function apply() {
        // Re-query: the container is replaced on every swap.
        results = document.getElementById('report-results') || results;
        if (!results) {
            form.submit();
            return;
        }
        if (inFlight) {
            inFlight.abort();
        }
        var controller = new AbortController();
        inFlight = controller;

        var url = '/reports?' + filterParams().toString();

        results.setAttribute('aria-busy', 'true');
        results.classList.add('is-updating');

        fetch(url + '&partial=true', { signal: controller.signal })
            .then(function (response) {
                if (!response.ok) {
                    throw new Error('HTTP ' + response.status);
                }
                return response.text();
            })
            .then(function (html) {
                // The response is the whole results fragment (same id), so the
                // container itself is replaced and re-queried.
                results.outerHTML = html;
                results = document.getElementById('report-results');
                if (results) {
                    clearBusy(results);
                }
                inFlight = null;
                syncUrl();
            })
            .catch(function (error) {
                if (error && error.name === 'AbortError') {
                    return; // superseded by a newer selection
                }
                inFlight = null;
                if (results) {
                    clearBusy(results);
                }
                // No live response (network/500): fall back to the plain GET.
                form.submit();
            });
    }

    Array.prototype.forEach.call(selects, function (select) {
        select.addEventListener('change', apply);
    });

    // Enter (or any implicit submit) must not reload the whole page.
    form.addEventListener('submit', function (event) {
        event.preventDefault();
        apply();
    });

    // "Clear filters" in the empty state: reset every control, stay live.
    document.addEventListener('click', function (event) {
        var link = event.target && event.target.closest
            ? event.target.closest('[data-clear-filters]')
            : null;
        if (!link) {
            return;
        }
        event.preventDefault();
        Array.prototype.forEach.call(selects, function (select) {
            // status's "no filter" sentinel is ALL, not "".
            select.value = select.id === 'status' ? 'ALL' : '';
        });
        apply();
        var status = document.getElementById('status');
        if (status) {
            status.focus();
        }
    });
})();
