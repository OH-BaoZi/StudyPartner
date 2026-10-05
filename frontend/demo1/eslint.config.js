import js from '@eslint/js'
import pluginVue from 'eslint-plugin-vue'
import prettier from 'eslint-config-prettier'
import globals from 'globals'

/**
 * ESLint 9 flat config。规则从宽：目标是拦真错误 + 统一风格基线，
 * 不阻塞开发；格式细节交给 Prettier（见 .prettierrc.json）。
 */
export default [
  { ignores: ['dist/**', 'node_modules/**', '*.cjs'] },
  js.configs.recommended,
  ...pluginVue.configs['flat/recommended'],
  prettier,
  {
    languageOptions: {
      ecmaVersion: 'latest',
      sourceType: 'module',
      globals: { ...globals.browser }
    },
    rules: {
      // 组件名允许单词（Index.vue 等既有命名）
      'vue/multi-word-component-names': 'off',
      // 存量代码大量 console.debug/error 用于排障，保留
      'no-console': 'off',
      'no-unused-vars': ['warn', { argsIgnorePattern: '^_', caughtErrors: 'none' }],
      // 未使用的组件导入在 <script setup> 中是正常用法（模板使用）
      'vue/no-unused-components': 'off',
      // 属性顺序等强规则暂不启用，避免大范围 churn
      'vue/attributes-order': 'off',
      'vue/max-attributes-per-line': 'off',
      'vue/singleline-html-element-content-newline': 'off',
      'vue/html-self-closing': 'off',
      'vue/html-indent': 'off',
      'vue/html-closing-bracket-newline': 'off',
      'vue/first-attribute-linebreak': 'off'
    }
  }
]
