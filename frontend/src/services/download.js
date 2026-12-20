import api from './api';

export default async function download(path, name) {
  try {
    const blob = await api.get(path, { responseType: 'blob' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(blob);
    link.download = name;
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 30000);
  } catch (err) {
    window.alert(err.message);
  }
}
