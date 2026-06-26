import { ElMessage, ElNotification } from 'element-plus'

/** 批量上传证书 — 弹窗内结果摘要 */
export function getUploadResultMeta(result) {
  if (!result) return null
  const { totalFiles = 0, matchedCount = 0, unmatchedCount = 0 } = result

  if (matchedCount === 0) {
    return {
      alertType: 'error',
      icon: 'error',
      title: '本批未能关联任何记录',
      description:
        '请核对：① 是否已通过 Excel 导入获奖数据；② 上传文件名是否与表中「证书文件名」完全一致（如 79-81.jpg）。',
      hint: '修正文件名后，可重新选择本批文件再次上传。'
    }
  }

  if (unmatchedCount > 0) {
    return {
      alertType: 'warning',
      icon: 'warning',
      title: `部分成功：${matchedCount} 条已关联，${unmatchedCount} 个未匹配`,
      description: `本批共 ${totalFiles} 个文件，已成功写入 ${matchedCount} 条竞赛记录。`,
      hint: '未匹配的文件名见下方列表，请改名后单独再传一批。'
    }
  }

  return {
    alertType: 'success',
    icon: 'success',
    title: '本批全部关联成功',
    description: `已将 ${totalFiles} 张证书成功关联到对应竞赛记录，可在列表中预览或发起智能识别。`,
    hint: matchedCount < totalFiles
      ? '部分文件对应多条记录，均已更新。'
      : '如还有更多证书，请继续选择下一批（每次最多 20 张）。'
  }
}

/** 批量上传证书 — 右上角通知 */
export function notifyUploadResult(result) {
  const meta = getUploadResultMeta(result)
  if (!meta) return

  ElNotification({
    title: meta.title,
    message: `${meta.description} ${meta.hint}`,
    type: meta.alertType,
    duration: meta.alertType === 'success' ? 5000 : 8000,
    position: 'top-right'
  })

  if (meta.alertType === 'success') {
    ElMessage.success(`已成功关联 ${result.matchedCount} 条记录`)
  } else if (meta.alertType === 'warning') {
    ElMessage.warning(`成功 ${result.matchedCount} 条，未匹配 ${result.unmatchedCount} 个`)
  } else {
    ElMessage.error('本批证书均未匹配，请检查文件名')
  }
}

/** 批量上传证书 — 异常通知 */
export function notifyUploadError(err) {
  const msg = err?.message || ''
  if (msg.includes('Network Error') || msg.includes('ERR_CONNECTION') || msg.includes('连接')) {
    ElNotification({
      title: '无法连接服务器',
      message: '请确认 IDEA 中后端已启动，且控制台显示 Tomcat started on port 8080。',
      type: 'error',
      duration: 8000,
      position: 'top-right'
    })
    ElMessage.error('后端未连接，请先启动后端服务')
    return
  }
  if (msg.includes('每次最多')) {
    ElMessage.warning(msg)
    return
  }
  ElNotification({
    title: '上传失败',
    message: msg || '请稍后重试；若持续失败，请查看 IDEA 后端控制台日志。',
    type: 'error',
    duration: 6000,
    position: 'top-right'
  })
  ElMessage.error(msg || '上传失败，请稍后重试')
}

/** 批量识别 — 弹窗内结果摘要 */
export function getRecognizeResultMeta(summary) {
  if (!summary) return null
  const { successCount, failCount, passedCount, diffCount, cancelled, remainingCount } = summary

  if (cancelled) {
    return {
      alertType: 'warning',
      title: '批量识别已终止',
      description: `已完成 ${successCount} 条，失败 ${failCount} 条，剩余 ${remainingCount} 条未处理。`,
      hint: '后续记录不会再调用 Kimi API。可随时重新打开批量识别继续处理。'
    }
  }

  if (successCount === 0) {
    return {
      alertType: 'error',
      title: '批量识别未成功',
      description: '本批记录均未能完成 Kimi 识别，常见原因是 API 限流(429) 或 Key 未配置。',
      hint: '请稍等几分钟后重试，或减少单次识别数量。'
    }
  }

  if (failCount > 0) {
    return {
      alertType: 'warning',
      title: `识别完成：成功 ${successCount} 条，失败 ${failCount} 条`,
      description: `其中信息一致 ${passedCount} 条，存在差异 ${diffCount} 条。失败明细见下表。`,
      hint: '可取消勾选「跳过已识别」后，对失败记录再次批量识别。'
    }
  }

  return {
    alertType: 'success',
    title: '批量识别全部完成',
    description: `共识别 ${successCount} 条：信息一致 ${passedCount} 条，存在差异 ${diffCount} 条。`,
    hint: '请前往「证书智能审核」查看比对详情并确认通过或驳回。'
  }
}

/** 批量识别 — 右上角通知 */
export function notifyRecognizeResult(summary) {
  const meta = getRecognizeResultMeta(summary)
  if (!meta) return

  ElNotification({
    title: meta.title,
    message: `${meta.description} ${meta.hint}`,
    type: meta.alertType,
    duration: meta.alertType === 'success' ? 6000 : 8000,
    position: 'top-right'
  })

  if (meta.alertType === 'success') {
    ElMessage.success(`识别完成：${summary.successCount} 条，一致 ${summary.passedCount}，不一致 ${summary.diffCount}`)
  } else if (summary.cancelled) {
    ElMessage.warning(`已终止：完成 ${summary.successCount} 条，剩余 ${summary.remainingCount} 条未处理`)
  } else if (meta.alertType === 'warning') {
    ElMessage.warning(`成功 ${summary.successCount} 条，失败 ${summary.failCount} 条`)
  } else {
    ElMessage.error('识别全部失败，请检查 Kimi API 配置或稍后重试')
  }
}
