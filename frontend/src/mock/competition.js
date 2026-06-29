export const yearOptions = ['2026', '2025', '2024', '2023']

export const competitionLevelOptions = ['国家级', '省级', '市级', '校级']

export const awardLevelOptions = ['特等奖', '一等奖', '二等奖', '三等奖', '优秀奖', '金奖', '银奖', '铜奖']

export const semesterOptions = ['第一学期', '第二学期']

export const educationLevelOptions = ['本科', '专科', '研究生']

export const statusMap = {
  passed: { label: '审核通过', type: 'success' },
  pending: { label: '待审核', type: 'warning' },
  diff: { label: '信息不一致', type: 'danger' },
  recognizing: { label: '识别中', type: 'info' },
  noMaterial: { label: '缺少佐证材料', type: 'info' }
}

/** 判断记录是否缺少佐证材料（优先使用后端返回的 certificateAvailable 字段） */
export function isMissingCertificate(row) {
  // 后端明确标记文件未上传
  if (row?.certificateAvailable === false) return true
  // 后端标记文件已存在
  if (row?.certificateAvailable === true) return false
  // 降级：检查证书记录文件名是否为空（兼容旧接口或 mock 数据）
  const v = row?.certificateFileName
  return v == null || String(v).trim() === ''
}

/**
 * 根据行数据解析展示用的审核状态
 * — pending + 无证书文件 → 缺少佐证材料
 * — pending + 有证书文件 → 待审核
 */
export function resolveStatusLabel(row) {
  if (row.status === 'pending' && isMissingCertificate(row)) {
    return statusMap.noMaterial
  }
  return statusMap[row.status] || { label: row.status, type: '' }
}

export const mockAwardRecords = [
  {
    id: 1,
    year: '2026',
    competitionName: '蓝桥杯全国软件和信息技术专业人才大赛',
    competitionLevel: '省级',
    studentId: '20240001001',
    studentName: '张三',
    className: '软件24001',
    department: '软件学院',
    educationLevel: '本科',
    workName: 'Java软件开发大学B组',
    status: 'passed',
    competitionLeader: '李老师',
    instructor: '王老师',
    isTeam: false,
    teamName: '',
    isMainMember: true,
    awardLevel: '一等奖',
    awardSemester: '第二学期',
    awardDate: '2026-05-17',
    rewardLevel: '一等奖',
    innovationPractice: '2',
    remark: '',
    certificateFileName: 'demo-certificate.pdf'
  },
  {
    id: 2,
    year: '2026',
    competitionName: '全国大学生机器人与算法竞赛',
    competitionLevel: '国家级',
    studentId: '20240001002',
    studentName: '李四',
    className: '软件24001',
    department: '软件学院',
    educationLevel: '本科',
    workName: '个人赛',
    status: 'pending',
    competitionLeader: '李老师',
    instructor: '王老师',
    isTeam: false,
    teamName: '',
    isMainMember: true,
    awardLevel: '二等奖',
    awardSemester: '第二学期',
    awardDate: '2026-06-01',
    rewardLevel: '二等奖',
    innovationPractice: '2',
    remark: '',
    certificateFileName: ''
  },
  {
    id: 3,
    year: '2026',
    competitionName: '全国大学生机器人与算法竞赛',
    competitionLevel: '国家级',
    studentId: '20240001003',
    studentName: '王五',
    className: '计算机23001',
    department: '计算机学院',
    educationLevel: '本科',
    workName: '个人赛',
    status: 'diff',
    competitionLeader: '李老师',
    instructor: '王老师',
    isTeam: false,
    teamName: '',
    isMainMember: true,
    awardLevel: '三等奖',
    awardSemester: '第二学期',
    awardDate: '2026-06-01',
    rewardLevel: '三等奖',
    innovationPractice: '2',
    remark: '',
    certificateFileName: 'demo-certificate.jpg'
  },
  {
    id: 4,
    year: '2026',
    competitionName: '全国大学生机器人与算法竞赛',
    competitionLevel: '国家级',
    studentId: '20240001004',
    studentName: '赵六',
    className: '计算机23001',
    department: '计算机学院',
    educationLevel: '本科',
    workName: '个人赛',
    status: 'passed',
    competitionLeader: '李老师',
    instructor: '王老师',
    isTeam: false,
    teamName: '',
    isMainMember: true,
    awardLevel: '三等奖',
    awardSemester: '第二学期',
    awardDate: '2026-06-01',
    rewardLevel: '三等奖',
    innovationPractice: '2',
    remark: '',
    certificateFileName: ''
  },
  {
    id: 5,
    year: '2026',
    competitionName: '全国大学生机器人与算法竞赛',
    competitionLevel: '国家级',
    studentId: '20240001005',
    studentName: '孙七',
    className: '计算机23001',
    department: '计算机学院',
    educationLevel: '本科',
    workName: '个人赛',
    status: 'passed',
    competitionLeader: '李老师',
    instructor: '王老师',
    isTeam: false,
    teamName: '',
    isMainMember: true,
    awardLevel: '三等奖',
    awardSemester: '第二学期',
    awardDate: '2026-06-01',
    rewardLevel: '三等奖',
    innovationPractice: '2',
    remark: '',
    certificateFileName: ''
  },
  {
    id: 6,
    year: '2026',
    competitionName: '全国大学生机器人与算法竞赛',
    competitionLevel: '国家级',
    studentId: '20240001006',
    studentName: '周八',
    className: '计算机23001',
    department: '计算机学院',
    educationLevel: '本科',
    workName: '个人赛',
    status: 'passed',
    competitionLeader: '李老师',
    instructor: '王老师',
    isTeam: false,
    teamName: '',
    isMainMember: true,
    awardLevel: '三等奖',
    awardSemester: '第二学期',
    awardDate: '2026-06-01',
    rewardLevel: '三等奖',
    innovationPractice: '2',
    remark: '',
    certificateFileName: ''
  }
]

/** 模拟 OCR + 规则抽取结果（对接后端前用于演示） */
export function mockOcrExtract(record, fileName) {
  const base = {
    participantName: record.studentName,
    studentId: record.studentId,
    competitionName: record.competitionName,
    competitionLevel: record.competitionLevel,
    workName: record.workName,
    awardLevel: record.awardLevel,
    awardYear: record.year,
    awardDate: record.awardDate,
    supervisor: record.instructor,
    teamName: record.teamName || '',
    competitionGroup: deriveCompetitionGroup(record.workName),
    ocrConfidence: 0.94,
    processTimeMs: 4200,
    ocrProvider: '智能识别'
  }

  if (record.id === 3) {
    return {
      ...base,
      awardLevel: '二等奖',
      ocrConfidence: 0.88
    }
  }

  if (fileName && fileName.includes('蓝桥')) {
    return base
  }

  return {
    ...base,
    participantName: record.studentName,
    awardLevel: record.awardLevel
  }
}

export function compareFields(formData, extracted) {
  const identityMatched = isIdentityMatched(formData, extracted)
  const items = [
    compareYear(formData, extracted),
    compareText('competitionName', '竞赛名称', formData.competitionName, extracted.competitionName, true),
    compareLevel(formData, extracted),
    compareIdentityField('studentName', '姓名', formData.studentName, extracted.participantName, identityMatched, extracted),
    compareWorkName(formData, extracted),
    compareText('awardLevel', '获奖等级', formData.awardLevel, extracted.awardLevel, false, normalizeAwardLevel),
    compareInstructor(formData, extracted),
    compareText('competitionGroup', '竞赛组别', deriveCompetitionGroup(formData.workName), extracted.competitionGroup || deriveCompetitionGroup(extracted.workName), true),
    compareIdentityField('teamName', '组队名称', formData.isTeam ? formData.teamName : '-', extracted.teamName, identityMatched, extracted),
    compareAwardDate(formData, extracted)
  ]
  return items
}

export function buildCompareSummary(items) {
  const pick = (status) => items.filter((item) => item.status === status).map((item) => item.label).join('、') || '无'
  return {
    consistent: pick('match'),
    inconsistent: pick('mismatch'),
    unrecognized: pick('unrecognized')
  }
}

function compareYear(formData, extracted) {
  const form = blankToDash(formData.year)
  const cert = blankToDash(extracted.awardYear)
  if (!extracted.awardYear) return item('year', '年度', form, cert, 'unrecognized')
  // 剥离"年度"/"学年"后缀 + 提取纯数字年份比对
  const normForm = normalize(form).replace(/[年度学期限]+$/g, '')
  const normCert = normalize(cert).replace(/[年度学期限]+$/g, '')
  const yearForm = (normForm.match(/(20\d{2})/) || [])[1] || ''
  const yearCert = (normCert.match(/(20\d{2})/) || [])[1] || ''
  if (normForm === normCert || (yearForm && yearForm === yearCert) || String(extracted.competitionName || '').includes(formData.year)) {
    return item('year', '年度', form, cert, 'match')
  }
  return item('year', '年度', form, cert, 'mismatch')
}

function compareLevel(formData, extracted) {
  const mapped = mapCertificateLevel(extracted.competitionLevel)
  const form = blankToDash(formData.competitionLevel)
  const cert = blankToDash(mapped || extracted.competitionLevel)
  if (!mapped && !extracted.competitionLevel) return item('competitionLevel', '竞赛级别', form, cert, 'unrecognized')
  return item('competitionLevel', '竞赛级别', form, cert, normalize(form) === normalize(cert) ? 'match' : 'mismatch')
}

function compareWorkName(formData, extracted) {
  const form = blankToDash(formData.workName)
  const cert = blankToDash(extracted.workName)
  if (!extracted.workName) return item('workName', '获奖作品', form, cert, 'unrecognized')
  return item('workName', '获奖作品', form, cert, fuzzyTextMatch(form, cert) ? 'match' : 'mismatch')
}

function compareInstructor(formData, extracted) {
  const form = blankToDash(firstInstructor(formData.instructor))
  const cert = blankToDash(firstInstructor(extracted.supervisor))
  if (!extracted.supervisor) return item('instructor1', '指导教师1', form, cert, 'unrecognized')
  return item('instructor1', '指导教师1', form, cert, fuzzyTextMatch(form, cert) ? 'match' : 'mismatch')
}

function compareIdentityField(key, label, formValue, certValue, identityMatched, extracted) {
  const form = blankToDash(formValue)
  const cert = blankToDash(certValue)
  if (!extracted.participantName && !extracted.teamName) {
    return item(key, label, form, cert, 'unrecognized')
  }
  if (key === 'teamName' && form === '-') {
    return item(key, label, form, cert, identityMatched ? 'match' : 'unrecognized')
  }
  return item(key, label, form, cert, identityMatched ? 'match' : 'mismatch')
}

function compareAwardDate(formData, extracted) {
  const form = blankToDash(formData.awardDate)
  const cert = blankToDash(extracted.awardDate)
  if (!extracted.awardDate) return item('awardDate', '获奖时间', form, cert, 'unrecognized')
  const formDate = parseDate(formData.awardDate)
  const certDate = parseDate(extracted.awardDate)
  if (!formDate || !certDate) return item('awardDate', '获奖时间', form, cert, 'unrecognized')
  const months = Math.abs((formDate.getFullYear() - certDate.getFullYear()) * 12 + (formDate.getMonth() - certDate.getMonth()))
  return item('awardDate', '获奖时间', form, cert, months <= 6 ? 'match' : 'mismatch')
}

function compareText(key, label, formValue, certValue, fuzzy = false, normalizer = normalize) {
  const form = blankToDash(formValue)
  const cert = blankToDash(certValue)
  if (!certValue) return item(key, label, form, cert, 'unrecognized')
  const matched = fuzzy ? fuzzyTextMatch(form, cert) : normalizer(form) === normalizer(cert)
  return item(key, label, form, cert, matched ? 'match' : 'mismatch')
}

function item(key, label, form, cert, status) {
  return {
    key,
    label,
    form,
    cert,
    status,
    matched: status === 'match' ? true : status === 'mismatch' ? false : null
  }
}

function isIdentityMatched(formData, extracted) {
  return fuzzyTextMatch(formData.studentName, extracted.participantName)
    || fuzzyTextMatch(formData.teamName, extracted.teamName)
    || fuzzyTextMatch(formData.studentName, extracted.teamName)
    || fuzzyTextMatch(formData.teamName, extracted.participantName)
}

function mapCertificateLevel(certLevel) {
  const text = String(certLevel || '')
  if (!text) return ''
  if (text.includes('决赛')) return '国家级'
  if (text.includes('省赛') || text.includes('全国复赛') || text.includes('全国初赛') || text.includes('赛区') || text.includes('省级')) return '省级'
  return text
}

function deriveCompetitionGroup(workName) {
  const text = String(workName || '')
  const match = text.match(/([A-Za-z一二三四五六七八九十]+组|个人赛|团体赛|团队赛)/)
  return match ? match[1] : text
}

function firstInstructor(value) {
  return String(value || '').split(/[,，、;/\s]+/).filter(Boolean)[0] || ''
}

function normalizeAwardLevel(value) {
  return normalize(value).replace('金奖', '一等奖').replace('银奖', '二等奖').replace('铜奖', '三等奖')
}

function fuzzyTextMatch(left, right) {
  const a = normalize(left)
  const b = normalize(right)
  if (!a || !b) return false
  return a === b || a.includes(b) || b.includes(a)
}

function parseDate(value) {
  if (!value) return null
  // 中文数字 → 阿拉伯数字
  let text = String(value)
    // 月：长词优先
    .replace(/十二月/g, '12月').replace(/十一月/g, '11月').replace(/十月/g, '10月')
    .replace(/九月/g, '9月').replace(/八月/g, '8月').replace(/七月/g, '7月')
    .replace(/六月/g, '6月').replace(/五月/g, '5月').replace(/四月/g, '4月')
    .replace(/三月/g, '3月').replace(/二月/g, '2月').replace(/一月/g, '1月')
    // 日：长词优先
    .replace(/三十一日/g, '31日').replace(/三十日/g, '30日')
    .replace(/二十九日/g, '29日').replace(/二十八日/g, '28日')
    .replace(/二十七日/g, '27日').replace(/二十六日/g, '26日')
    .replace(/二十五日/g, '25日').replace(/二十四日/g, '24日')
    .replace(/二十三日/g, '23日').replace(/二十二日/g, '22日')
    .replace(/二十一日/g, '21日').replace(/二十日/g, '20日')
    .replace(/十九日/g, '19日').replace(/十八日/g, '18日')
    .replace(/十七日/g, '17日').replace(/十六日/g, '16日')
    .replace(/十五日/g, '15日').replace(/十四日/g, '14日')
    .replace(/十三日/g, '13日').replace(/十二日/g, '12日')
    .replace(/十一日/g, '11日').replace(/十日/g, '10日')
    .replace(/九日/g, '9日').replace(/八日/g, '8日')
    .replace(/七日/g, '7日').replace(/六日/g, '6日')
    .replace(/五日/g, '5日').replace(/四日/g, '4日')
    .replace(/三日/g, '3日').replace(/二日/g, '2日')
    .replace(/一日/g, '1日')
  // 替换分隔符，去除尾部多余的 "-"
  text = text.replace(/年/g, '-').replace(/月/g, '-').replace(/日/g, '').replace(/-+$/, '')
  const date = new Date(text)
  if (!Number.isNaN(date.getTime())) return date
  // 仅年月（如"2025-8"）→ 补充日为1号
  const m = text.match(/^(\d{4})-(\d{1,2})$/)
  if (m) return new Date(+m[1], +m[2] - 1, 1)
  return null
}

function blankToDash(value) {
  const text = String(value ?? '').trim()
  return text ? text : '-'
}

function normalize(value) {
  return String(value ?? '')
    .trim()
    .replace(/\s+/g, '')
    .toLowerCase()
}
