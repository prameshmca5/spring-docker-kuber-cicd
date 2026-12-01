import { createContext } from 'react';

// The context object lives in its own (non-component) file so AuthContext.jsx
// exports only a component, which React Fast Refresh needs.
export const AuthContext = createContext();
