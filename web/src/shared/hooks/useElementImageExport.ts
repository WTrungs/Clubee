import { useMutation } from '@tanstack/react-query'
import { toast } from 'sonner'
import { saveBlob } from '@/shared/lib/saveBlob'

interface ImageExportInput {
  element: HTMLElement
  fileName: string
}

export function useElementImageExport() {
  const mutation = useMutation({
    mutationFn: async ({ element, fileName }: ImageExportInput) => {
      const { toBlob } = await import('html-to-image')
      const backgroundColor = getComputedStyle(element).getPropertyValue('--card').trim() || getComputedStyle(document.body).backgroundColor
      const blob = await toBlob(element, {
        backgroundColor,
        width: element.scrollWidth,
        height: element.scrollHeight,
        pixelRatio: Math.min(window.devicePixelRatio || 1, 2),
        cacheBust: true,
      })
      if (!blob) throw new Error('Không tạo được ảnh.')
      return { blob, fileName }
    },
    meta: { silentError: true },
    onSuccess: ({ blob, fileName }) => {
      saveBlob(blob, fileName)
      toast.success('Đã tạo ảnh, trình duyệt đang tải về.')
    },
    onError: () => toast.error('Không tạo được ảnh. Bạn thử lại sau.'),
  })
  return {
    exportImage: (element: HTMLElement | null, fileName: string) => {
      if (element && !mutation.isPending) mutation.mutate({ element, fileName })
    },
    pending: mutation.isPending,
  }
}
