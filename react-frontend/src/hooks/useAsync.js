import { useCallback, useEffect, useEffectEvent, useState } from 'react';
import { errorMessage } from '../utils/format';

// Loads data when `key` changes (or reload() is called) and tracks
// loading / error. `loader` returns a promise of the data.
export default function useAsync(loader, key = '') {
    const [state, setState] = useState({ loading: true, data: null, error: null });
    const [nonce, setNonce] = useState(0);
    const load = useEffectEvent(loader);

    useEffect(() => {
        let active = true;
        load().then(
            (data) => { if (active) setState({ loading: false, data, error: null }); },
            (err) => { if (active) setState({ loading: false, data: null, error: errorMessage(err, 'Could not load data. Is the backend running?') }); },
        );
        return () => { active = false; };
    }, [key, nonce]);

    const reload = useCallback(() => setNonce((n) => n + 1), []);
    return { ...state, reload };
}
