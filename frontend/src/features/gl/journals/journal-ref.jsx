import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { http } from '@/lib/api-client';

const numbers = new Map();

/** Link to a GL journal shown by its document number (JE-…); falls back to #id when the user cannot read GL. */
export function JournalRef({ id }) {
  const [label, setLabel] = useState(`#${id}`);

  useEffect(() => {
    let active = true;
    setLabel(`#${id}`);
    if (!numbers.has(id)) {
      numbers.set(
        id,
        http.get(`/api/gl/journals/${id}`).then(
          j => j.number,
          () => `#${id}`,
        ),
      );
    }
    numbers.get(id).then(n => {
      if (active) setLabel(n);
    });
    return () => {
      active = false;
    };
  }, [id]);

  return <Link to={`/gl/journals/${id}`}>{label}</Link>;
}
